/**
 * Pure helpers for schema v2 aggregates (see KTS-WEB/docs/firestore-schema-v2.md).
 * Kept free of firebase imports so they can be unit-tested with `node --test`.
 */

// Türkiye has been on UTC+3 all year since 2016 (no DST).
const ISTANBUL_OFFSET_MS = 3 * 60 * 60 * 1000;
const DAY_MS = 24 * 60 * 60 * 1000;

/** Firestore Timestamp | Date | {seconds} | {_seconds} → Date (or null). */
function toDate(value) {
  if (!value) return null;
  if (value instanceof Date) return value;
  if (typeof value.toDate === "function") return value.toDate();
  if (typeof value.seconds === "number") return new Date(value.seconds * 1000);
  if (typeof value._seconds === "number") return new Date(value._seconds * 1000);
  return null;
}

/** "YYYY-MM-DD" of the given instant in Europe/Istanbul. */
function dayKey(date) {
  return new Date(date.getTime() + ISTANBUL_OFFSET_MS).toISOString().slice(0, 10);
}

/** [start, end) instants of an Istanbul calendar day. */
function dayBounds(key) {
  const [y, m, d] = key.split("-").map(Number);
  const start = new Date(Date.UTC(y, m - 1, d) - ISTANBUL_OFFSET_MS);
  return { start, end: new Date(start.getTime() + DAY_MS) };
}

/** Legacy numeric fields were sometimes stored as strings. */
function toNum(value) {
  if (typeof value === "number") return Number.isFinite(value) ? value : 0;
  if (typeof value === "string") {
    const n = parseInt(value, 10);
    return Number.isNaN(n) ? 0 : n;
  }
  return 0;
}

/** Aggregate one day's study documents (plain data objects) into a DailyStats payload. */
function summarizeDay(key, studies) {
  let minutes = 0;
  let questions = 0;
  const bySubject = {};
  for (const s of studies) {
    const m = toNum(s.toplamCalisma);
    const q = toNum(s["çözülenSoru"]);
    minutes += m;
    questions += q;
    const ders = typeof s.dersAdi === "string" && s.dersAdi.trim() ? s.dersAdi : "Diğer";
    const cur = bySubject[ders] || { minutes: 0, questions: 0 };
    bySubject[ders] = { minutes: cur.minutes + m, questions: cur.questions + q };
  }
  return { date: key, minutes, questions, studyCount: studies.length, bySubject };
}

/** Distinct day keys touched by a write (before and/or after). */
function affectedDayKeys(before, after) {
  const keys = new Set();
  for (const d of [before, after]) {
    const ts = d ? toDate(d.timestamp) : null;
    if (ts) keys.add(dayKey(ts));
  }
  return [...keys];
}

module.exports = { ISTANBUL_OFFSET_MS, toDate, dayKey, dayBounds, toNum, summarizeDay, affectedDayKeys };
