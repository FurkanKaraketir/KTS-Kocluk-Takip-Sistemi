package com.karaketir.coachingapp.models

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.karaketir.coachingapp.curriculum.StudyLabels
import com.karaketir.coachingapp.services.SchemaV2

class Duty(
    var konuAdi: String,
    var toplamCalisma: String,
    var studyOwnerID: String,
    var dersAdi: String,
    var tur: String,
    var cozulenSoru: String,
    var bitisZamani: Timestamp,
    var dutyID: String,
    var dutyTamamlandi: Boolean,
    var program: String? = null,
    var temaId: String? = null,
    var temaAdi: String? = null,
    var sinif: Int? = null,
    /** Schema v2: original goal + accumulated progress (null for duties created before v2). */
    var targetMinutes: Long? = null,
    var targetQuestions: Long? = null,
    var doneMinutes: Long = 0,
    var doneQuestions: Long = 0,
) {
    companion object {
        fun fromDocument(doc: DocumentSnapshot, ownerId: String): Duty {
            val program = doc.getString("program")
            val turRaw = doc.getString("tür").orEmpty()
            val temaAdi = doc.getString("temaAdi")
            val konuAdiRaw = doc.getString("konuAdi").orEmpty()
            val sinif = doc.getLong("sinif")?.toInt()
            return Duty(
                konuAdi = StudyLabels.studyTrackingLabel(program, turRaw, temaAdi, konuAdiRaw),
                toplamCalisma = doc.get("toplamCalisma").toString(),
                studyOwnerID = ownerId,
                dersAdi = doc.getString("dersAdi").orEmpty(),
                tur = StudyLabels.studyTypeLabel(program, turRaw, sinif, temaAdi),
                cozulenSoru = doc.get("çözülenSoru").toString(),
                bitisZamani = doc.getTimestamp("bitisZamani")!!,
                dutyID = doc.id,
                dutyTamamlandi = doc.getBoolean("tamamlandi") == true,
                program = program,
                temaId = doc.getString("temaId"),
                temaAdi = temaAdi,
                sinif = sinif,
                targetMinutes = (doc.get("target") as? Map<*, *>)?.get("minutes")?.let { SchemaV2.toNum(it) },
                targetQuestions = (doc.get("target") as? Map<*, *>)?.get("questions")?.let { SchemaV2.toNum(it) },
                doneMinutes = SchemaV2.toNum((doc.get("progress") as? Map<*, *>)?.get("minutes")),
                doneQuestions = SchemaV2.toNum((doc.get("progress") as? Map<*, *>)?.get("questions")),
            )
        }
    }
}
