const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { onDocumentWritten } = require("firebase-functions/v2/firestore");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore, FieldValue, AggregateField } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const { dayBounds, summarizeDay, affectedDayKeys, toDate } = require("./stats");

initializeApp();

// ---------------------------------------------------------------------------
// Schema v2 aggregates (KTS-WEB/docs/firestore-schema-v2.md)
//
// DailyStats and Student.summary are recomputed from the source documents on every write, so
// they stay correct no matter which client version (old Android build, new web, ...) did the write.
// ---------------------------------------------------------------------------

const STUDENT_PATH = "School/{kurumKodu}/Student/{studentId}";

/** Recompute School/{k}/Student/{uid}/DailyStats/{day} from that day's Studies (transactional). */
async function recomputeDailyStats(db, studentRef, key) {
  const { start, end } = dayBounds(key);
  const studiesQuery = studentRef.collection("Studies")
      .where("timestamp", ">=", start)
      .where("timestamp", "<", end);
  const dailyRef = studentRef.collection("DailyStats").doc(key);

  await db.runTransaction(async (tx) => {
    const snap = await tx.get(studiesQuery);
    if (snap.empty) {
      tx.delete(dailyRef);
      return;
    }
    const payload = summarizeDay(key, snap.docs.map((d) => d.data()));
    tx.set(dailyRef, { ...payload, updatedAt: FieldValue.serverTimestamp() });
  });
}

/** Recompute summary.lastStudyAt / totalMinutes / totalQuestions on the student doc. */
async function recomputeStudySummary(studentRef) {
  const studentSnap = await studentRef.get();
  if (!studentSnap.exists) return; // account deleted; don't resurrect a ghost doc

  const studies = studentRef.collection("Studies");
  const [latest, totals] = await Promise.all([
    studies.orderBy("timestamp", "desc").limit(1).get(),
    studies.aggregate({
      minutes: AggregateField.sum("toplamCalisma"),
      questions: AggregateField.sum("çözülenSoru"),
    }).get(),
  ]);

  const last = latest.docs[0] ? toDate(latest.docs[0].get("timestamp")) : null;
  await studentRef.set({
    summary: {
      lastStudyAt: last ?? FieldValue.delete(),
      totalMinutes: totals.data().minutes ?? 0,
      totalQuestions: totals.data().questions ?? 0,
      updatedAt: FieldValue.serverTimestamp(),
    },
  }, { merge: true });
}

exports.onStudyWritten = onDocumentWritten(`${STUDENT_PATH}/Studies/{studyId}`, async (event) => {
  const db = getFirestore();
  const { kurumKodu, studentId } = event.params;
  const studentRef = db.collection("School").doc(kurumKodu).collection("Student").doc(studentId);

  const before = event.data?.before?.exists ? event.data.before.data() : null;
  const after = event.data?.after?.exists ? event.data.after.data() : null;

  for (const key of affectedDayKeys(before, after)) {
    await recomputeDailyStats(db, studentRef, key);
  }
  await recomputeStudySummary(studentRef);
});

exports.onRatingWritten = onDocumentWritten(`${STUDENT_PATH}/Degerlendirme/{ratingId}`, async (event) => {
  const db = getFirestore();
  const { kurumKodu, studentId } = event.params;
  const studentRef = db.collection("School").doc(kurumKodu).collection("Student").doc(studentId);

  const studentSnap = await studentRef.get();
  if (!studentSnap.exists) return;

  const latest = await studentRef.collection("Degerlendirme")
      .orderBy("degerlendirmeDate", "desc").limit(1).get();
  const doc = latest.docs[0];
  await studentRef.set({
    summary: {
      lastRating: doc
        ? { stars: Number(doc.get("yildizSayisi")) || 0, at: toDate(doc.get("degerlendirmeDate")) }
        : FieldValue.delete(),
      updatedAt: FieldValue.serverTimestamp(),
    },
  }, { merge: true });
});

const TOPIC_PREFIX = "/topics/";

/**
 * Callable: send data-only FCM to a topic (HTTP v1 via Admin SDK).
 *
 * Client payload: { target, type, title, body }
 * - target: "/topics/{name}" (legacy format) or "{name}"
 * - type: MESSAGE | DUTY | STUDY_UPDATE | GENERAL
 */
exports.sendNotification = onCall(async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Giriş gerekli");
  }

  const uid = request.auth.uid;
  const { target, type, title, body } = request.data ?? {};

  if (!target || !type || !title || !body) {
    throw new HttpsError("invalid-argument", "target, type, title ve body zorunludur");
  }

  if (typeof target !== "string" || typeof type !== "string" ||
      typeof title !== "string" || typeof body !== "string") {
    throw new HttpsError("invalid-argument", "Geçersiz alan türü");
  }

  const topic = normalizeTopic(target.trim());
  if (!topic) {
    throw new HttpsError("invalid-argument", "Geçersiz hedef");
  }

  const db = getFirestore();
  const userSnap = await db.collection("User").doc(uid).get();
  if (!userSnap.exists) {
    throw new HttpsError("permission-denied", "Kullanıcı bulunamadı");
  }

  const user = userSnap.data();
  if (user.personType !== "Teacher") {
    throw new HttpsError("permission-denied", "Yalnızca öğretmenler bildirim gönderebilir");
  }

  const kurumKodu = String(user.kurumKodu ?? "");
  await assertTopicAllowed(db, uid, kurumKodu, topic);

  const allowedTypes = ["MESSAGE", "DUTY", "STUDY_UPDATE", "GENERAL"];
  if (!allowedTypes.includes(type)) {
    throw new HttpsError("invalid-argument", "Geçersiz bildirim türü");
  }

  const message = {
    topic,
    data: {
      type,
      title,
      body,
    },
    android: {
      priority: "high",
    },
  };

  try {
    await getMessaging().send(message);
  } catch (err) {
    console.error("FCM send failed:", err);
    throw new HttpsError("internal", err.message || "Bildirim gönderilemedi");
  }

  return { success: true };
});

function normalizeTopic(target) {
  if (target.startsWith(TOPIC_PREFIX)) {
    return target.slice(TOPIC_PREFIX.length);
  }
  return target;
}

async function assertTopicAllowed(db, teacherUid, kurumKodu, topic) {
  if (topic === teacherUid) {
    return;
  }

  if (kurumKodu && topic === kurumKodu) {
    return;
  }

  if (!kurumKodu) {
    throw new HttpsError("permission-denied", "Kurum kodu tanımlı değil");
  }

  const studentSnap = await db
      .collection("School")
      .doc(kurumKodu)
      .collection("Student")
      .doc(topic)
      .get();

  if (!studentSnap.exists) {
    throw new HttpsError("permission-denied", "Bu hedefe bildirim gönderme yetkiniz yok");
  }

  const studentTeacher = studentSnap.data()?.teacher;
  if (studentTeacher !== teacherUid) {
    throw new HttpsError("permission-denied", "Bu öğrenciye bildirim gönderme yetkiniz yok");
  }
}
