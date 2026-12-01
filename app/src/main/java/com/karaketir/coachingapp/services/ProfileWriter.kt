package com.karaketir.coachingapp.services

import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Profile fields live in both User/{uid} and School/{k}/{Student|Teacher}/{uid} until the
 * "contract" phase (KTS-WEB/docs/firestore-schema-v2.md). Always write both in ONE batch so the
 * two copies can't drift. Web twin: KTS-WEB/src/lib/schema/profileWriter.ts.
 *
 * Returns Tasks so existing listener-style call sites keep working.
 */
object ProfileWriter {

    private fun refs(db: FirebaseFirestore, kurumKodu: String, personType: String, uid: String) =
        db.collection("User").document(uid) to
            db.collection("School").document(kurumKodu).collection(personType).document(uid)

    fun create(
        db: FirebaseFirestore,
        kurumKodu: String,
        personType: String,
        uid: String,
        data: Map<String, Any>,
    ): Task<Void> {
        val (user, school) = refs(db, kurumKodu, personType, uid)
        return db.batch().set(user, data).set(school, data).commit()
    }

    fun update(
        db: FirebaseFirestore,
        kurumKodu: String,
        personType: String,
        uid: String,
        updates: Map<String, Any>,
    ): Task<Void> {
        val (user, school) = refs(db, kurumKodu, personType, uid)
        return db.batch().update(user, updates).update(school, updates).commit()
    }

    fun delete(db: FirebaseFirestore, kurumKodu: String, personType: String, uid: String): Task<Void> {
        val (user, school) = refs(db, kurumKodu, personType, uid)
        return db.batch().delete(school).delete(user).commit()
    }
}
