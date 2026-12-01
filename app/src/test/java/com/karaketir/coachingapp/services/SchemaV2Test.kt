package com.karaketir.coachingapp.services

import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Same cases as KTS-WEB/src/lib/schema/keys.test.ts: keep them in sync. */
class SchemaV2Test {

    private fun utc(iso: String): Date =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .parse(iso)!!

    @Test
    fun slug_foldsTurkishAndPunctuation() {
        assertEquals("turkce-edebiyat", SchemaV2.slug("Türkçe-Edebiyat"))
        assertEquals("ingilizce-9-12", SchemaV2.slug("İngilizce (9-12)"))
        assertEquals("isik-ve-g-sekil-olcu", SchemaV2.slug("Işık ve Ğ Şekil Ölçü"))
        assertEquals("diger", SchemaV2.slug("  Diğer  "))
        assertEquals("", SchemaV2.slug(null))
    }

    @Test
    fun dayKey_usesIstanbulDay() {
        assertEquals("2026-11-18", SchemaV2.dayKey(utc("2026-11-17T21:30:00Z")))
        assertEquals("2026-11-17", SchemaV2.dayKey(utc("2026-11-17T20:59:59Z")))
        assertEquals("2026-11-18", SchemaV2.dayKey(utc("2026-11-18T00:00:00Z")))
    }

    @Test
    fun dayBounds_halfOpenIstanbulDay() {
        val (start, end) = SchemaV2.dayBounds("2026-11-18")
        assertEquals(utc("2026-11-17T21:00:00Z"), start)
        assertEquals(utc("2026-11-18T21:00:00Z"), end)
    }

    @Test
    fun dayKeyRange_keepsMidnightStart() {
        val r = SchemaV2.dayKeyRange(utc("2026-11-10T21:00:00Z"), utc("2026-11-17T21:00:00Z"))
        assertEquals("2026-11-11" to "2026-11-17", r)
    }

    @Test
    fun dayKeyRange_skipsPartialStartDay() {
        val r = SchemaV2.dayKeyRange(utc("2026-11-11T12:00:00Z"), utc("2026-11-18T12:00:00Z"))
        assertEquals("2026-11-12" to "2026-11-18", r)
    }

    @Test
    fun studyDocId_variants() {
        val ts = utc("2026-11-18T09:00:00Z")
        assertEquals(
            "2026-11-18__matematik__tyt-turev",
            SchemaV2.studyDocId(ts, "Matematik", "legacy", "TYT", "Türev", null),
        )
        assertEquals("tymm-abc-12", SchemaV2.topicKey("tymm", null, "x", "AbC_12"))
        assertEquals(
            "2026-11-18__paragraf__paragraf",
            SchemaV2.studyDocId(ts, "Paragraf", null, null, "Paragraf", null),
        )
    }

    @Test
    fun toNum_toleratesLegacyStrings() {
        assertEquals(45L, SchemaV2.toNum("45"))
        assertEquals(12L, SchemaV2.toNum(12))
        assertEquals(0L, SchemaV2.toNum("abc"))
        assertEquals(0L, SchemaV2.toNum(null))
    }
}
