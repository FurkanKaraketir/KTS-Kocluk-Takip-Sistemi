package com.karaketir.coachingapp

import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestore
import com.google.firebase.Firebase
import com.karaketir.coachingapp.curriculum.CurriculumProgram
import com.karaketir.coachingapp.databinding.ActivityAddPrgrphPrblmBinding
import com.karaketir.coachingapp.services.StudyEntry
import com.karaketir.coachingapp.services.StudyWriter
import com.karaketir.coachingapp.services.WorldTimeApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.*

class AddPrgrphPrblmActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAddPrgrphPrblmBinding
    private lateinit var db: FirebaseFirestore
    private lateinit var auth: FirebaseAuth
    private var soruDk = 0
    private var soruSayi = 0
    private var kurumKodu = 763455


    @SuppressLint("SimpleDateFormat", "SetTextI18n")
    override fun onCreate(savedInstanceState: Bundle?) {
        binding = ActivityAddPrgrphPrblmBinding.inflate(layoutInflater)
        super.onCreate(savedInstanceState)
        setContentView(binding.root)

        auth = Firebase.auth
        db = Firebase.firestore

        val cal = Calendar.getInstance()
        val cal2 = Calendar.getInstance()
        val paragrafTitle = binding.paragrafTitle
        val paragrafSaveButton = binding.paragrafSaveButton
        val currentTestsMinutesEditText = binding.paragrafDkEditText
        val currentTestsEditText = binding.paragrafSoruEditText
        val tarihSecButton = binding.studyDateButton

        val intent = intent
        val program = CurriculumProgram.LEGACY.firestoreValue
        val subjectType = "TYT"

        val dersAdi = intent.getStringExtra("dersAdi").toString()
        kurumKodu = intent.getStringExtra("kurumKodu").toString().toInt()
        val sinif = intent.getIntExtra("sinif", intent.getIntExtra("grade", 0))
        val retrofit = Retrofit.Builder().baseUrl("https://worldtimeapi.org")
            .addConverterFactory(GsonConverterFactory.create()).build()

        val worldTimeApi = retrofit.create(WorldTimeApi::class.java)

        lifecycleScope.launch {
            val currentTime = try {
                // Cleartext HTTP was blocked on Android 9+, so this never worked; cap it so it can't stall the screen.
                withTimeoutOrNull(3_000) { worldTimeApi.getCurrentTime() }
            } catch (e: Exception) {
                println(e.localizedMessage)
                null
            }




            tarihSecButton.setOnClickListener {

                val year = cal2.get(Calendar.YEAR)
                val month = cal2.get(Calendar.MONTH)
                val day = cal2.get(Calendar.DAY_OF_MONTH)

                val dpd = DatePickerDialog(this@AddPrgrphPrblmActivity, { _, year2, monthOfYear, dayOfMonth ->
                    tarihSecButton.text = ("Çalışma Tarihi: $dayOfMonth/${monthOfYear + 1}/$year2")
                    cal.set(year2, monthOfYear, dayOfMonth, 0, 0, 0)
                    cal2.set(year2, monthOfYear, dayOfMonth, 0, 0, 0)
                }, year, month, day)

                dpd.show()
            }

            if (currentTime != null) {
                //turn string to date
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
            paragrafTitle.text = dersAdi

            paragrafSaveButton.setOnClickListener {
                paragrafSaveButton.isClickable = false

                if (currentTestsMinutesEditText.text.toString().isEmpty()) {
                    currentTestsMinutesEditText.error = "Bu Alanı Boş Bırakamazsın!"
                    paragrafSaveButton.isClickable = true
                    return@setOnClickListener
                }
                currentTestsMinutesEditText.error = null
                soruDk = currentTestsMinutesEditText.text.toString().toIntOrNull() ?: -1

                if (currentTestsEditText.text.toString().isEmpty()) {
                    currentTestsEditText.error = "Bu Alanı Boş Bırakamazsın!"
                    paragrafSaveButton.isClickable = true
                    return@setOnClickListener
                }
                currentTestsEditText.error = null
                soruSayi = currentTestsEditText.text.toString().toIntOrNull() ?: -1

                Toast.makeText(
                    this@AddPrgrphPrblmActivity, "Lütfen Bekleyiniz...", Toast.LENGTH_SHORT
                ).show()

                lifecycleScope.launch {
                    try {
                        // Schema v2: one atomic batch (study merge via increment, matching
                        // duties, LastReports). Replaces the nested snapshot-listener chain.
                        StudyWriter.recordStudy(
                            db,
                            kurumKodu.toString(),
                            auth.uid.toString(),
                            StudyEntry(
                                dersAdi = dersAdi,
                                konuAdi = dersAdi,
                                program = program,
                                tur = subjectType,
                                sinif = sinif.takeIf { it > 0 },
                                lectureMinutes = 0,
                                testMinutes = soruDk,
                                questions = soruSayi,
                                timestamp = cal2.time,
                            ),
                            dutiesDueAfter = cal2.time,
                        )
                        Toast.makeText(
                            this@AddPrgrphPrblmActivity, "İşlem Başarılı!", Toast.LENGTH_SHORT
                        ).show()
                        finish()
                    } catch (e: Exception) {
                        Toast.makeText(
                            this@AddPrgrphPrblmActivity, e.localizedMessage, Toast.LENGTH_SHORT
                        ).show()
                        paragrafSaveButton.isClickable = true
                    }
                }
            }
        }
    }
}
