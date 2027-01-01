package com.avisera

import com.avisera.calendar.Repeat
import com.avisera.calendar.repeatIn
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.test.assertEquals

class RepeatTests {
    private fun date(text: String) = LocalDate.parse(text)

    @Test
    fun `finds the days of a series`() {
        fun days(repeat: Repeat, start: String, chosen: List<Int>, from: String, count: Int, until: String? = null) =
            (0L until count).map { date(from).plusDays(it) }
                .filter { repeat.occursOn(it, date(start), until?.let(::date), chosen) }.map { it.toString() }

        assertEquals(listOf("2027-01-02", "2027-01-03"), days(Repeat.DAILY, "2027-01-02", listOf(), "2027-01-01", 5, "2027-01-03"))
        assertEquals(listOf("2027-01-04", "2027-01-08"), days(Repeat.WEEKLY, "2027-01-01", listOf(1, 5), "2027-01-02", 7))
        assertEquals(listOf("2027-03-31"), days(Repeat.MONTHLY, "2027-01-01", listOf(31), "2027-02-01", 59))
        assertEquals(listOf("2028-02-29"), days(Repeat.YEARLY, "2027-01-01", listOf(229), "2027-01-01", 730))
    }

    @Test
    fun `reads repeat words`() {
        val expected = mapOf(
            "gym every day 7am" to (Repeat.DAILY to listOf<Int>()),
            "standup every monday and friday" to (Repeat.WEEKLY to listOf(1, 5)),
            "futsal setiap hari minggu" to (Repeat.WEEKLY to listOf(7)),
            "futsal setiap sabtu" to (Repeat.WEEKLY to listOf(6)),
            "review setiap minggu" to (Repeat.WEEKLY to listOf()),
            "bayar listrik setiap bulan tanggal 5" to (Repeat.MONTHLY to listOf(5)),
            "pay rent every month on the 1st" to (Repeat.MONTHLY to listOf(1)),
            "anniversary every year 17 August" to (Repeat.YEARLY to listOf()),
            "meeting on monday" to null,
        )
        expected.forEach { (input, value) -> assertEquals(value, repeatIn(input), input) }
    }
}
