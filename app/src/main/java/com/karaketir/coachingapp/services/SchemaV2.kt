package com.karaketir.coachingapp.services

import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Schema v2 keys and day helpers. The contract lives in KTS-WEB/docs/firestore-schema-v2.md.
 * Web twin: KTS-WEB/src/lib/schema/keys.js. Keep both in sync (same test cases in SchemaV2Test).
 *
 * Plain millisecond arithmetic (no java.time) so it stays a line-for-line twin of keys.js.
 */
object SchemaV2 {

    const val SCHEMA_VERSION = 2L

    /** Türkiye: UTC+3 all year since 2016. */
    const val ISTANBUL_OFFSET_MS = 3L * 60 * 60 * 1000
    const val DAY_MS = 24L * 60 * 60 * 1000

    private val TR_FOLD = mapOf(
        'ç' to 'c', 'ğ' to 'g', 'ı' to 'i', 'ö' to 'o', 'ş' to 's', 'ü' to 'u',
        'â' to 'a', 'î' to 'i', 'û' to 'u',
    )
    private val NON_ALNUM = Regex("[^a-z0-9]+")
    private val COMBINING = Regex("\\p{M}+")

    /** Stable ASCII slug for ids: Turkish letters folded, other runs → "-". */
    fun slug(value: String?): String {
        val lower = (value ?: "")
            .replace("İ", "i")
            .replace("I", "ı")
            .lowercase(Locale.ROOT)
        val folded = buildString(lower.length) { lower.forEach { append(TR_FOLD[it] ?: it) } }
        return Normalizer.normalize(folded, Normalizer.Form.NFKD)
            .replace(COMBINING, "")
            .replace(NON_ALNUM, "-")
            .trim('-')
    }

    private fun utcFormat(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

    /** "yyyy-MM-dd" of an instant in Europe/Istanbul. */
    fun dayKey(date: Date): String = utcFormat().format(Date(date.time + ISTANBUL_OFFSET_MS))

    /** Half-open [start, end) instants of an Istanbul calendar day. */
    fun dayBounds(key: String): Pair<Date, Date> {
        val utcMidnight = utcFormat().parse(key)!!.time
        val start = utcMidnight - ISTANBUL_OFFSET_MS
        return Date(start) to Date(start + DAY_MS)
    }

    /** Inclusive day-key range for a [start, end) Date range (schema doc "Range → day keys"). */
    fun dayKeyRange(start: Date, end: Date): Pair<String, String> {
        val msIntoDay = Math.floorMod(start.time + ISTANBUL_OFFSET_MS, DAY_MS)
        val from = if (msIntoDay < 60_000) start else Date(start.time + DAY_MS)
        return dayKey(from) to dayKey(Date(end.time - 1))
    }

    fun topicKey(program: String?, tur: String?, konuAdi: String?, temaId: String?): String = when {
        program == "tymm" && !temaId.isNullOrBlank() -> "tymm-${slug(temaId)}"
        !tur.isNullOrBlank() -> "${slug(tur)}-${slug(konuAdi)}"
        else -> slug(konuAdi)
    }

    /** Deterministic study doc id: one doc per (day, subject, topic). */
    fun studyDocId(
        timestamp: Date,
        dersAdi: String,
        program: String?,
        tur: String?,
        konuAdi: String?,
        temaId: String?,
    ): String = "${dayKey(timestamp)}__${slug(dersAdi)}__${topicKey(program, tur, konuAdi, temaId)}"

    /** Legacy numeric fields may be strings. */
    fun toNum(value: Any?): Long = when (value) {
        is Number -> value.toLong()
        is String -> value.trim().toLongOrNull() ?: value.trim().toDoubleOrNull()?.toLong() ?: 0L
        else -> 0L
    }
}
