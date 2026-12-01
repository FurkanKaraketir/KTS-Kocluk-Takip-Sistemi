package com.karaketir.coachingapp

import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Toast
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.firestore
import com.google.firebase.Firebase
import com.karaketir.coachingapp.databinding.ActivityGoalEnterBinding
import java.util.UUID

class GoalEnterActivity : AppCompatActivity(), AdapterView.OnItemSelectedListener {

    private lateinit var binding: ActivityGoalEnterBinding

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore
    private var dersler = ArrayList<String>()
    private var secilenDers = ""
    private var kurumKodu = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        binding = ActivityGoalEnterBinding.inflate(layoutInflater)
        super.onCreate(savedInstanceState)
        setContentView(binding.root)

        auth = Firebase.auth
        db = Firebase.firestore
        val toplamCalisma = binding.hedefToplamCalismaEditText
        val cozulenSoru = binding.hedefToplamSoruEditText
        val goalSave = binding.goalSave
        val studentID = intent.getStringExtra("studentID").toString()
        val dersAdiSpinner = binding.hedefDersSpinner
        kurumKodu = intent.getStringExtra("kurumKodu").toString().toInt()


        db.collection("Lessons").orderBy("dersAdi", Query.Direction.ASCENDING)
            .addSnapshotListener { value, _ ->
                if (value != null) {
                    for (document in value) {
                        dersler.add(document.get("dersAdi").toString())
                    }


                    val studentAdapter = ArrayAdapter(
                        this@GoalEnterActivity, android.R.layout.simple_spinner_item, dersler
                    )

                    studentAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                    dersAdiSpinner.adapter = studentAdapter
                    dersAdiSpinner.onItemSelectedListener = this


                }
            }


        val documentID = UUID.randomUUID()


        goalSave.setOnClickListener {
            if (toplamCalisma.text.toString().isNotEmpty()) {
                toplamCalisma.error = null

                if (cozulenSoru.text.toString().isNotEmpty()) {
                    cozulenSoru.error = null


                    val minutes = toplamCalisma.text.toString().toIntOrNull()
                    val questions = cozulenSoru.text.toString().toIntOrNull()
                    if (minutes == null || minutes < 0) {
                        toplamCalisma.error = "Geçerli bir sayı girin"
                        return@setOnClickListener
                    }
                    if (questions == null || questions < 0) {
                        cozulenSoru.error = "Geçerli bir sayı girin"
                        return@setOnClickListener
                    }
                    goalSave.isClickable = false

                    val data = hashMapOf(
                        "dersAdi" to secilenDers,
                        "toplamCalisma" to minutes,
                        "çözülenSoru" to questions
                    )
                    val goals = db.collection("School").document(kurumKodu.toString())
                        .collection("Student").document(studentID).collection("HaftalikHedefler")

                    // One-shot read. The old snapshot listener was never removed, so a later edit of
                    // the same subject re-fired it and wrote this screen's stale values back.
                    goals.whereEqualTo("dersAdi", secilenDers).get()
                        .addOnSuccessListener { value ->
                            val target = value.documents.firstOrNull()?.reference
                                ?: goals.document(documentID.toString())
                            target.set(data)
                                .addOnSuccessListener { finish() }
                                .addOnFailureListener {
                                    goalSave.isClickable = true
                                    Toast.makeText(this, it.localizedMessage, Toast.LENGTH_SHORT).show()
                                }
                        }
                        .addOnFailureListener {
                            goalSave.isClickable = true
                            Toast.makeText(this, it.localizedMessage, Toast.LENGTH_SHORT).show()
                        }


                } else {
                    cozulenSoru.error = "Bu Alan Boş Bırakılamaz"
                }

            } else {
                toplamCalisma.error = "Bu Alan Boş Bırakılamaz"
            }
        }

    }

    override fun onItemSelected(p0: AdapterView<*>?, p1: View?, p2: Int, p3: Long) {
        secilenDers = dersler[p2]
    }

    override fun onNothingSelected(p0: AdapterView<*>?) {
    }
}