package com.karaketir.coachingapp.services

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import java.util.Date

/**
 * Schema v2 study + duty writes (KTS-WEB/docs/firestore-schema-v2.md).
 * Web twin: KTS-WEB/src/lib/schema/studyWriter.ts.
 */
data class StudyEntry(
    val dersAdi: String,
    val konuAdi: String,
    val program: String,
    /** Legacy study type (TYT/AYT/…); null for Maarif. */
    val tur: String? = null,
    val sinif: Int? = null,
    val temaId: String? = null,
    val temaAdi: String? = null,
    val lectureMinutes: Int,
    val testMinutes: Int,
    val questions: Int,
    /** The study day chosen by the student. */
    val timestamp: Date,
)

object StudyWriter {

    /** Per-entry sanity limits; same as web MAX_ENTRY_MINUTES / MAX_ENTRY_QUESTIONS. */
    const val MAX_ENTRY_MINUTES = 24 * 60
    const val MAX_ENTRY_QUESTIONS = 2000

    /** User-facing error message, or null when valid. Mirrors web validateStudyEntry. */
    fun validate(lectureMinutes: Int, testMinutes: Int, questions: Int): String? = when {
        lectureMinutes < 0 || testMinutes < 0 || questions < 0 -> "Lütfen geçerli sayılar girin"
        lectureMinutes + testMinutes == 0 && questions == 0 -> "Süre veya soru sayısı girin"
        lectureMinutes + testMinutes > MAX_ENTRY_MINUTES ->
            "Tek kayıtta en fazla $MAX_ENTRY_MINUTES dakika girilebilir"
        questions > MAX_ENTRY_QUESTIONS -> "Tek kayıtta en fazla $MAX_ENTRY_QUESTIONS soru girilebilir"
        else -> null
    }

    fun docId(e: StudyEntry): String =
        SchemaV2.studyDocId(e.timestamp, e.dersAdi, e.program, e.tur, e.konuAdi, e.temaId)

    /** Legacy + v2 fields written on every study (numbers go through `increment()`). */
    fun buildStudyPayload(e: StudyEntry, id: String): HashMap<String, Any> {
        val lecture = e.lectureMinutes.coerceAtLeast(0).toLong()
        val test = e.testMinutes.coerceAtLeast(0).toLong()
        val questions = e.questions.coerceAtLeast(0).toLong()
        val payload = hashMapOf<String, Any>(
            // v2
            "schemaVersion" to SchemaV2.SCHEMA_VERSION,
            "date" to SchemaV2.dayKey(e.timestamp),
            "subjectKey" to SchemaV2.slug(e.dersAdi),
            "topicKey" to SchemaV2.topicKey(e.program, e.tur, e.konuAdi, e.temaId),
            "updatedAt" to FieldValue.serverTimestamp(),
            // legacy (still read by every existing screen and by old app versions)
            "id" to id,
            "timestamp" to e.timestamp,
            "dersAdi" to e.dersAdi,
            "konuAdi" to e.konuAdi,
            "program" to e.program,
            "konuAnlatımı" to FieldValue.increment(lecture),
            "konuTestiDK" to FieldValue.increment(test),
            "toplamCalisma" to FieldValue.increment(lecture + test),
            "çözülenSoru" to FieldValue.increment(questions),
        )
        if (!e.tur.isNullOrBlank()) payload["tür"] = e.tur
        if (e.sinif != null && e.sinif > 0) payload["sinif"] = e.sinif
        if (!e.temaId.isNullOrBlank()) payload["temaId"] = e.temaId
        if (!e.temaAdi.isNullOrBlank()) payload["temaAdi"] = e.temaAdi
        return payload
    }

    private fun Query.matchingTopic(e: StudyEntry): Query = when {
        e.program == "tymm" && !e.temaId.isNullOrBlank() ->
            whereEqualTo("program", "tymm").whereEqualTo("temaId", e.temaId)
        !e.tur.isNullOrBlank() -> whereEqualTo("tür", e.tur).whereEqualTo("konuAdi", e.konuAdi)
        else -> whereEqualTo("konuAdi", e.konuAdi)
    }

    /**
     * Record a study atomically: merge into the deterministic day/topic doc, update matching open
     * duties (legacy remaining − / progress +), and touch LastReports, all in one batch.
     */
    suspend fun recordStudy(
        db: FirebaseFirestore,
        kurumKodu: String,
        studentId: String,
        entry: StudyEntry,
        dutiesDueAfter: Date = Date(),
    ): String {
        validate(entry.lectureMinutes, entry.testMinutes, entry.questions)
            ?.let { throw IllegalArgumentException(it) }
        require(kurumKodu.isNotBlank() && kurumKodu != "0") {
            "Kurum kodu bulunamadı. Lütfen tekrar giriş yapın."
        }
        val studentRef = db.collection("School").document(kurumKodu)
            .collection("Student").document(studentId)
        val id = docId(entry)
        val minutes = (entry.lectureMinutes.coerceAtLeast(0) + entry.testMinutes.coerceAtLeast(0)).toLong()
        val questions = entry.questions.coerceAtLeast(0).toLong()

        val duties = studentRef.collection("Duties")
            .whereEqualTo("dersAdi", entry.dersAdi)
            .matchingTopic(entry)
            .whereGreaterThan("bitisZamani", dutiesDueAfter)
            .get().await()

        val batch = db.batch()
        batch.set(
            studentRef.collection("Studies").document(id),
            buildStudyPayload(entry, id),
            SetOptions.merge(),
        )

        for (duty in duties.documents) {
            val rawMinutes = duty.get("toplamCalisma")
            val rawQuestions = duty.get("çözülenSoru")
            val remainingMinutes = SchemaV2.toNum(rawMinutes) - minutes
            val remainingQuestions = SchemaV2.toNum(rawQuestions) - questions
            // increment() on a string field would *replace* it, so legacy strings get an absolute write.
            val update = hashMapOf<String, Any>(
                "toplamCalisma" to
                    if (rawMinutes is Number) FieldValue.increment(-minutes) else remainingMinutes,
                "çözülenSoru" to
                    if (rawQuestions is Number) FieldValue.increment(-questions) else remainingQuestions,
                "progress.minutes" to FieldValue.increment(minutes),
                "progress.questions" to FieldValue.increment(questions),
            )
            if (remainingMinutes <= 0 && remainingQuestions <= 0) update["tamamlandi"] = true
            batch.update(duty.reference, update)
        }

        batch.set(
            db.collection("School").document(kurumKodu).collection("LastReports").document(studentId),
            hashMapOf("id" to studentId, "timestamp" to FieldValue.serverTimestamp()),
        )

        batch.commit().await()
        return id
    }

    /** v2 fields to add when creating a duty (legacy fields stay as "remaining"). */
    fun dutyV2Fields(targetMinutes: Int, targetQuestions: Int): Map<String, Any> = mapOf(
        "schemaVersion" to SchemaV2.SCHEMA_VERSION,
        "target" to mapOf("minutes" to targetMinutes.toLong(), "questions" to targetQuestions.toLong()),
        "progress" to mapOf("minutes" to 0L, "questions" to 0L),
    )
}
