package com.karaketir.coachingapp

import com.karaketir.coachingapp.services.SchemaV2

import android.annotation.SuppressLint
import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.firestore
import com.google.firebase.Firebase
import com.karaketir.coachingapp.adapter.RatingsRecyclerAdapter
import com.karaketir.coachingapp.databinding.ActivityPreviousRatingsBinding
import com.karaketir.coachingapp.models.Rating

class PreviousRatingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPreviousRatingsBinding
    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore
    private lateinit var recyclerAdapter: RatingsRecyclerAdapter
    private var ratingsList = ArrayList<Rating>()
    private var kurumKodu = 0
    private var personType = ""

    @SuppressLint("NotifyDataSetChanged")
    override fun onCreate(savedInstanceState: Bundle?) {
        binding = ActivityPreviousRatingsBinding.inflate(layoutInflater)
        super.onCreate(savedInstanceState)
        setContentView(binding.root)

        auth = Firebase.auth
        db = Firebase.firestore

        kurumKodu = intent.getStringExtra("kurumKodu").toString().toInt()
        personType = intent.getStringExtra("personType").toString()
        val recyclerView = binding.previousRatingsRecyclerView

        recyclerView.layoutManager = LinearLayoutManager(applicationContext)
        recyclerAdapter = RatingsRecyclerAdapter(ratingsList)
        recyclerView.adapter = recyclerAdapter
        val id = intent.getStringExtra("studentID").toString()


        if (personType == "Teacher") {


            db.collection("School").document(kurumKodu.toString()).collection("Student")
                .document(id).collection("Degerlendirme")
                .orderBy("degerlendirmeDate", Query.Direction.DESCENDING)
                .addSnapshotListener { degerlendirmeler, _ ->
                    if (degerlendirmeler != null) {
                        ratingsList.clear()
                        for (degerlendirme in degerlendirmeler) {
                            val yildizSayisi = SchemaV2.toNum(degerlendirme.get("yildizSayisi")).toInt()
                            val date = degerlendirme.get("degerlendirmeDate") as Timestamp
                            val currentRating = Rating(yildizSayisi, date)
                            ratingsList.add(currentRating)
                        }
                        recyclerAdapter.notifyDataSetChanged()
                    }
                }

        } else {

            db.collection("School").document(kurumKodu.toString()).collection("Student")
                .document(auth.uid.toString()).collection("Degerlendirme")
                .orderBy("degerlendirmeDate", Query.Direction.DESCENDING)
                .addSnapshotListener { degerlendirmeler, _ ->
                    if (degerlendirmeler != null) {
                        ratingsList.clear()
                        for (degerlendirme in degerlendirmeler) {
                            val yildizSayisi = SchemaV2.toNum(degerlendirme.get("yildizSayisi")).toInt()
                            val date = degerlendirme.get("degerlendirmeDate") as Timestamp
                            val currentRating = Rating(yildizSayisi, date)
                            ratingsList.add(currentRating)
                        }
                        recyclerAdapter.notifyDataSetChanged()
                    }
                }

        }


    }
}