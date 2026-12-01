package com.karaketir.coachingapp

import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.firestore
import com.google.firebase.Firebase
import com.karaketir.coachingapp.curriculum.CurriculumProgram
import com.karaketir.coachingapp.databinding.ActivityEnterStudyBinding
import kotlinx.coroutines.tasks.await
import com.karaketir.coachingapp.services.WorldTimeApi
import com.karaketir.coachingapp.services.StudyEntry
import com.karaketir.coachingapp.services.StudyWriter
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.Calendar

@Suppress("UNCHECKED_CAST")
class EnterStudyActivity : AppCompatActivity() {

    private lateinit var binding: ActivityEnterStudyBinding
    private lateinit var auth: FirebaseAuth
    private var konuAdlari = mutableListOf<String>()
    private var konuDk = 0
    private var soruDk = 0
    private var soruSayi = 0

    private lateinit var db: FirebaseFirestore
    private var kurumKodu = 0
    private var secilenKonu = ""
    private var secilenDocumentID = ""
    private var program = CurriculumProgram.LEGACY.firestoreValue
    private var isMaarif = false
    private var sinif = 0
    private var temaId = ""
    private var temaAdi = ""

    @SuppressLint("SetTextI18n", "SimpleDateFormat")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEnterStudyBinding.inflate(layoutInflater)
        setContentView(binding.root)
        auth = Firebase.auth
        db = Firebase.firestore

        kurumKodu = intent.getStringExtra("kurumKodu")?.toIntOrNull() ?: 0

        val textInputCurrentMinutes = binding.TextInputCurrentMinutes
        val textInputCurrentTestsMinutes = binding.TextInputCurrentTestsMinutes
        val textInputCurrentTests = binding.TextInputCurrentTests

        val currentMinutesEditText = binding.currentMinutesEditText
        val currentTestsMinutesEditText = binding.currentTestsMinutesEditText
        val currentTestsEditText = binding.currentTestsEditText
        val tarihSecButton = binding.studyDateButton


        val spinner = binding.studySpinner
        var subjectType = intent.getStringExtra("studyType")
        val dersAdi = intent.getStringExtra("dersAdi")
        program = intent.getStringExtra("program") ?: CurriculumProgram.LEGACY.firestoreValue
        if (subjectType == "Maarif" && program != CurriculumProgram.TYMM.firestoreValue) {
            program = CurriculumProgram.TYMM.firestoreValue
        }
        isMaarif = program == CurriculumProgram.TYMM.firestoreValue
        sinif = intent.getIntExtra("sinif", intent.getIntExtra("grade", 0))
        temaId = intent.getStringExtra("temaId").orEmpty()
        temaAdi = intent.getStringExtra("temaAdi").orEmpty()
        secilenKonu = if (isMaarif) temaAdi.ifBlank { dersAdi.orEmpty() } else ""

        val retrofit = Retrofit.Builder().baseUrl("https://worldtimeapi.org")
            .addConverterFactory(GsonConverterFactory.create()).build()

        val worldTimeApi = retrofit.create(WorldTimeApi::class.java)
        val cal = Calendar.getInstance()
        val cal2 = Calendar.getInstance()


        lifecycleScope.launch {
            if (sinif == 0) {
                sinif = resolveProfileGrade()
            }

            val currentTime = try {
                // Cleartext HTTP was blocked on Android 9+, so this never worked; cap it so it can't stall the screen.
                withTimeoutOrNull(3_000) { worldTimeApi.getCurrentTime() }
            } catch (e: Exception) {
                println(e.localizedMessage)
                null
            }
            // Use currentTime here or update UI


            tarihSecButton.setOnClickListener {

                val year = cal2.get(Calendar.YEAR)
                val month = cal2.get(Calendar.MONTH)
                val day = cal2.get(Calendar.DAY_OF_MONTH)

                val dpd =
                    DatePickerDialog(this@EnterStudyActivity, { _, year2, monthOfYear, dayOfMonth ->
                        tarihSecButton.text =
                            ("Çalışma Tarihi: $dayOfMonth/${monthOfYear + 1}/$year2")
                        cal.set(year2, monthOfYear, dayOfMonth, 0, 0, 0)
                        cal2.set(year2, monthOfYear, dayOfMonth, 0, 0, 0)
                    }, year, month, day)

                dpd.show()
            }
            if (currentTime != null) {

                val date = currentTime.datetime.split("T")[0]
                val time = currentTime.datetime.split("T")[1].split(".")[0]
                cal[Calendar.YEAR] = date.split("-")[0].toInt()
                cal[Calendar.MONTH] = date.split("-")[1].toInt() - 1
                cal[Calendar.DAY_OF_MONTH] = date.split("-")[2].toInt()
                cal[Calendar.HOUR_OF_DAY] = time.split(":")[0].toInt()
                cal[Calendar.MINUTE] = time.split(":")[1].toInt()
                cal[Calendar.SECOND] = time.split(":")[2].toInt()

                cal2[Calendar.YEAR] = date.split("-")[0].toInt()
                cal2[Calendar.MONTH] = date.split("-")[1].toInt() - 1
                cal2[Calendar.DAY_OF_MONTH] = date.split("-")[2].toInt()
                cal2[Calendar.HOUR_OF_DAY] = time.split(":")[0].toInt()
                cal2[Calendar.MINUTE] = time.split(":")[1].toInt()
                cal2[Calendar.SECOND] = time.split(":")[2].toInt()
                tarihSecButton.text =
                    ("Çalışma Tarihi: ${cal2[Calendar.DAY_OF_MONTH]}/${cal[Calendar.MONTH] + 1}/${cal2[Calendar.YEAR]}")


            } else {
                println("null")
            }
            textInputCurrentMinutes.hint = "Kaç Dakika Konu Çalıştın?"
            textInputCurrentMinutes.helperText = "Kaç Dakika Konu Çalıştın?"

            textInputCurrentTestsMinutes.hint = "Bu Konuda Kaç Dakika Test Çözdün?"
            textInputCurrentTestsMinutes.helperText = "Bu Konuda Kaç Dakika Test Çözdün?"

            textInputCurrentTests.hint = "Bu Konuda Kaç Tane Soru Çözdün?"
            textInputCurrentTests.helperText = "Bu Konuda Kaç Tane Sorusu Çözdün?"

            if (isMaarif) {
                binding.studySpinnerLayout.visibility = View.GONE
                binding.temaLabelText.visibility = View.VISIBLE
                binding.temaLabelText.text = if (temaAdi.isNotBlank()) {
                    getString(R.string.tema_seciniz) + " " + temaAdi
                } else {
                    dersAdi
                }
                binding.temaLabelText.isSelected = true
                val dateParams = binding.studyDateButton.layoutParams as android.widget.RelativeLayout.LayoutParams
                dateParams.addRule(android.widget.RelativeLayout.BELOW, R.id.temaLabelText)
                binding.studyDateButton.layoutParams = dateParams
            } else {
                binding.temaLabelText.visibility = View.GONE
            }

            if (!isMaarif && !subjectType.isNullOrBlank()) {
                loadKonuSpinner(dersAdi, subjectType, spinner)
            }

            val subjectTypeTitle = binding.subjectTypeTitle
            val studySaveButton = binding.studySaveButton





            subjectTypeTitle.text = if (isMaarif) {
                val temaPart = temaAdi.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                "$dersAdi · Maarif$temaPart"
            } else {
                "Tür: $subjectType"
            }
            subjectTypeTitle.isSelected = true

            studySaveButton.setOnClickListener {
                studySaveButton.isClickable = false

                cal[Calendar.HOUR_OF_DAY] = 0 // ! clear would not reset the hour of day !

                cal.clear(Calendar.MINUTE)
                cal.clear(Calendar.SECOND)
                cal.clear(Calendar.MILLISECOND)


                if (currentMinutesEditText.text.toString().isNotEmpty()) {
                    currentMinutesEditText.error = null

                    konuDk = currentMinutesEditText.text.toString().toIntOrNull() ?: -1

                    if (currentTestsMinutesEditText.text.toString().isNotEmpty()) {
                        currentTestsMinutesEditText.error = null
                        soruDk = currentTestsMinutesEditText.text.toString().toIntOrNull() ?: -1

                        if (currentTestsEditText.text.toString().isNotEmpty()) {
                            currentTestsEditText.error = null

                            soruSayi = currentTestsEditText.text.toString().toIntOrNull() ?: -1


                            Toast.makeText(
                                this@EnterStudyActivity, "Lütfen Bekleyiniz...", Toast.LENGTH_SHORT
                            ).show()

                            lifecycleScope.launch {
                                try {
                                    // Schema v2: one atomic batch (study merge via increment,
                                    // matching duties, LastReports). No read-modify-write.
                                    StudyWriter.recordStudy(
                                        db,
                                        kurumKodu.toString(),
                                        auth.uid.toString(),
                                        StudyEntry(
                                            dersAdi = dersAdi.orEmpty(),
                                            konuAdi = if (isMaarif) temaAdi.ifBlank { dersAdi.orEmpty() } else secilenKonu,
                                            program = program,
                                            tur = if (isMaarif) null else subjectType,
                                            sinif = sinif.takeIf { it > 0 },
                                            temaId = temaId.takeIf { isMaarif && it.isNotBlank() },
                                            temaAdi = temaAdi.takeIf { isMaarif && it.isNotBlank() },
                                            lectureMinutes = konuDk,
                                            testMinutes = soruDk,
                                            questions = soruSayi,
                                            timestamp = cal2.time,
                                        ),
                                        dutiesDueAfter = cal2.time,
                                    )
                                    Toast.makeText(
                                        this@EnterStudyActivity,
                                        "İşlem Başarılı!",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    finish()
                                } catch (e: Exception) {
                                    Toast.makeText(
                                        this@EnterStudyActivity,
                                        e.localizedMessage,
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    studySaveButton.isClickable = true
                                }
                            }

                        } else {
                            currentTestsEditText.error = "Bu Alanı Boş Bırakamazsın!"
                            studySaveButton.isClickable = true

                        }


                    } else {
                        currentTestsMinutesEditText.error = "Bu Alanı Boş Bırakamazsın!"
                        studySaveButton.isClickable = true

                    }


                } else {
                    currentMinutesEditText.error = "Bu Alanı Boş Bırakamazsın!"
                    studySaveButton.isClickable = true

                }
            }

        }

    }

    private fun loadKonuSpinner(dersAdi: String?, subjectType: String?, spinner: android.widget.Spinner) {
        lifecycleScope.launch {
            try {
                val value = db.collection("Lessons").document(dersAdi.toString()).collection(subjectType!!)
                    .orderBy("konuAdi", Query.Direction.ASCENDING)
                    .get().await()
                konuAdlari.clear()
                for (document in value) {
                    try {
                        val arrayType = document.get("arrayType") as ArrayList<String>
                        if ("konu" in arrayType) {
                            konuAdlari.add(document.get("konuAdi").toString())
                        }
                    } catch (e: Exception) {
                        Toast.makeText(this@EnterStudyActivity, e.localizedMessage, Toast.LENGTH_SHORT).show()
                    }
                }
                val studyAdapter = ArrayAdapter(
                    this@EnterStudyActivity,
                    android.R.layout.simple_spinner_dropdown_item,
                    konuAdlari,
                )
                studyAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                spinner.adapter = studyAdapter
                spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(p0: AdapterView<*>?, p1: View?, position: Int, p3: Long) {
                        secilenKonu = konuAdlari[position]
                        lifecycleScope.launch {
                            resolveKonuDocumentId(dersAdi, subjectType, secilenKonu)
                        }
                    }

                    override fun onNothingSelected(p0: AdapterView<*>?) = Unit
                }
            } catch (e: Exception) {
                Toast.makeText(this@EnterStudyActivity, e.localizedMessage, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private suspend fun resolveKonuDocumentId(dersAdi: String?, subjectType: String, konuAdi: String) {
        val snap = db.collection("Lessons").document(dersAdi.toString())
            .collection(subjectType)
            .whereEqualTo("konuAdi", konuAdi)
            .get().await()
        secilenDocumentID = snap.documents.firstOrNull()?.get("id")?.toString().orEmpty()
    }

    private suspend fun resolveProfileGrade(): Int {
        return try {
            val uid = auth.uid ?: return 12
            val userSnap = db.collection("User").document(uid).get().await()
            userSnap.getLong("grade")?.toInt()
                ?: userSnap.getString("grade")?.toIntOrNull()
                ?: 12
        } catch (_: Exception) {
            12
        }
    }

}
