package com.avisera

import com.avisera.calendar.relativeDate
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.test.assertEquals

class RelativeDateTests {
    @Test
    fun `resolves common English and Indonesian day words`() {
        val today = LocalDate.parse("2027-01-31")
        val expected = mapOf(
            "gym tonight at 19:00" to "2027-01-31", "nanti malam belajar" to "2027-01-31",
            "study tomorrow 8pm" to "2027-02-01", "besok olahraga" to "2027-02-01",
            "the day after tomorrow" to "2027-02-02", "bayar listrik lusa" to "2027-02-02",
            "dentist 15 February" to null,
        )
        expected.forEach { (input, date) -> assertEquals(date?.let(LocalDate::parse), relativeDate(input, today), input) }
    }
}
