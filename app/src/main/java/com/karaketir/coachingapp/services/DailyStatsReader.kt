package com.karaketir.coachingapp.services

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.util.Date

/**
 * Schema v2 aggregate reads (KTS-WEB/docs/firestore-schema-v2.md).
 * Web twin: KTS-WEB/src/lib/schema/dailyStats.ts.
 */
data class DailyStat(
    val date: String,
    val minutes: Int,
    val questions: Int,
    val studyCount: Int,
    val bySubject: Map<String, StudyTotals>,
)

object DailyStatsReader {

    private val mutex = Mutex()
    @Volatile private var statsV2: Boolean? = null

    /** `Settings/schema.statsV2`, read once per process. Set by scripts/migrate-v2.mjs. */
    suspend fun isStatsV2(db: FirebaseFirestore): Boolean {
        statsV2?.let { return it }
        return mutex.withLock {
            statsV2 ?: runCatching {
                db.collection("Settings").document("schema").get().await().getBoolean("statsV2") == true
            }.getOrDefault(false).also { statsV2 = it }
        }
    }

    fun parse(doc: DocumentSnapshot): DailyStat {
        val raw = doc.get("bySubject") as? Map<*, *> ?: emptyMap<Any, Any>()
        val bySubject = raw.entries.associate { (k, v) ->
            val m = v as? Map<*, *>
            k.toString() to StudyTotals(
                minutes = SchemaV2.toNum(m?.get("minutes")).toInt(),
                questions = SchemaV2.toNum(m?.get("questions")).toInt(),
            )
        }
        return DailyStat(
            date = doc.getString("date") ?: doc.id,
            minutes = SchemaV2.toNum(doc.get("minutes")).toInt(),
            questions = SchemaV2.toNum(doc.get("questions")).toInt(),
            studyCount = SchemaV2.toNum(doc.get("studyCount")).toInt(),
            bySubject = bySubject,
        )
    }

    /** DailyStats docs of one student whose day lies in the [start, end) range. */
    suspend fun fetch(
        db: FirebaseFirestore,
        kurumKodu: String,
        studentId: String,
        start: Date,
        end: Date,
        limit: Long? = null,
    ): List<DailyStat> {
        val (fromKey, toKey) = SchemaV2.dayKeyRange(start, end)
        if (fromKey > toKey) return emptyList()
        // Doc id == day key, so filter on the id (no index needed).
        var query = db.collection("School").document(kurumKodu)
            .collection("Student").document(studentId)
            .collection("DailyStats")
            .whereGreaterThanOrEqualTo(FieldPath.documentId(), fromKey)
            .whereLessThanOrEqualTo(FieldPath.documentId(), toKey)
        if (limit != null) query = query.limit(limit)
        return query.get().await().documents.map(::parse)
    }

    fun sumBySubject(stats: List<DailyStat>): Map<String, StudyTotals> {
        val out = mutableMapOf<String, StudyTotals>()
        for (s in stats) for ((ders, t) in s.bySubject) {
            val cur = out[ders] ?: StudyTotals()
            out[ders] = StudyTotals(cur.minutes + t.minutes, cur.questions + t.questions)
        }
        return out
    }

    fun total(stats: List<DailyStat>): StudyTotals =
        StudyTotals(stats.sumOf { it.minutes }, stats.sumOf { it.questions })
}
