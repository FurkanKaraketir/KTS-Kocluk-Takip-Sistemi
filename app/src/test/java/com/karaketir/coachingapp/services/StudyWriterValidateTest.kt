package com.karaketir.coachingapp.services

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Same cases as KTS-WEB/src/lib/schema/schema.test.ts "validateStudyEntry". */
class StudyWriterValidateTest {

    @Test
    fun acceptsNormalEntry() {
        assertNull(StudyWriter.validate(30, 20, 40))
    }

    @Test
    fun rejectsEmptyEntry() {
        assertTrue(StudyWriter.validate(0, 0, 0)!!.contains("Süre"))
    }

    @Test
    fun rejectsTyposAndBadInput() {
        assertTrue(StudyWriter.validate(6000, 0, 0)!!.contains("dakika"))
        assertTrue(StudyWriter.validate(10, 0, 5000)!!.contains("soru"))
        // Unparseable input is mapped to -1 by the screens.
        assertNotNull(StudyWriter.validate(-1, 0, 1))
    }
}
