package com.karrarabdali.languages

import com.karrarabdali.languages.models.ExamBands
import com.karrarabdali.languages.models.ExamItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/// The full practice tests' scale works out as on the website (learn.js) and in the iOS app.
class ExamBandsCheck {
    @Test
    fun halfBandsRoundUp() {
        // IELTS rounds a quarter up to the next half band
        assertEquals(4.5, ExamBands.half(4.25))
        assertEquals(7.5, ExamBands.half(7.25))
        assertEquals(7.0, ExamBands.half(7.2))
        assertEquals("7.0", ExamBands.text(7.0))
        assertEquals("6.5", ExamBands.text(6.5))
    }

    @Test
    fun tablesAndLevels() {
        val table = listOf(listOf(39.0, 9.0), listOf(30.0, 7.0), listOf(1.0, 1.0), listOf(0.0, 0.0))
        assertEquals(7.0, ExamBands.lookup(table, 31.0))
        assertEquals(0.0, ExamBands.lookup(table, 0.0))
        assertEquals("C1", ExamBands.cefr(7.0, "ielts"))
        assertEquals("B2", ExamBands.cefr(5.5, "ielts"))
        assertEquals("B1", ExamBands.cefr(3.5, "toefl"))
    }

    @Test
    fun typedAnswers() {
        val phone = ExamItem(n = 2, accept = listOf("07946552318", "07946 552 318"))
        assertTrue(phone.isRight("07946-552-318", limit = 1))
        val word = ExamItem(n = 3, accept = listOf("trailer"))
        assertFalse(word.isRight("a small trailer", limit = 2))
        assertTrue(word.isRight("Trailer.", limit = 2))
    }
}
