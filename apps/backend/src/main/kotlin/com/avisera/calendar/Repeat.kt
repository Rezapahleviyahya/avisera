package com.avisera.calendar

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.MonthDay

enum class Repeat {
    NONE, DAILY, WEEKLY, MONTHLY, YEARLY;

    /** The value in repeat_days that stands for [date]. */
    fun key(date: LocalDate): Int? = when (this) {
        NONE, DAILY -> null
        WEEKLY -> date.dayOfWeek.value
        MONTHLY -> date.dayOfMonth
        YEARLY -> date.monthValue * 100 + date.dayOfMonth
    }

    fun isValidDay(day: Int): Boolean = when (this) {
        NONE, DAILY -> false
        WEEKLY -> day in 1..7
        MONTHLY -> day in 1..31
        YEARLY -> runCatching { MonthDay.of(day / 100, day % 100) }.isSuccess
    }

    /** A day of the month that a month does not have (31, or 29 February) is skipped. */
    fun occursOn(date: LocalDate, start: LocalDate, until: LocalDate?, days: List<Int>): Boolean = when {
        date < start || (until != null && date > until) -> false
        this == NONE -> date == start
        this == DAILY -> true
        else -> key(date) in days
    }
}

private val EVERY = Regex("""\b(every|each|setiap|tiap)\b""", RegexOption.IGNORE_CASE)
private val WEEKDAYS = mapOf(
    DayOfWeek.MONDAY to "monday|senin", DayOfWeek.TUESDAY to "tuesday|selasa",
    DayOfWeek.WEDNESDAY to "wednesday|rabu", DayOfWeek.THURSDAY to "thursday|kamis",
    DayOfWeek.FRIDAY to "friday|jumat", DayOfWeek.SATURDAY to "saturday|sabtu", DayOfWeek.SUNDAY to "sunday|minggu",
)
private val MONTH_DAY = Regex("""\b(?:tanggal|tgl)\s+(\d{1,2})\b|\b(\d{1,2})(?:st|nd|rd|th)\b""", RegexOption.IGNORE_CASE)

/** Reads "every day", "setiap senin dan jumat" and the like. Done in code because a small model is unreliable here. */
fun repeatIn(input: String): Pair<Repeat, List<Int>>? {
    fun has(words: String) = Regex("""\b($words)\b""", RegexOption.IGNORE_CASE).containsMatchIn(input)
    if (has("daily|(every|each) day|(setiap|tiap) hari(?! (senin|selasa|rabu|kamis|jumat|sabtu|minggu))")) return Repeat.DAILY to emptyList()
    if (!EVERY.containsMatchIn(input) && !has("weekly|monthly|yearly")) return null
    if (has("month|monthly|bulan")) {
        val days = MONTH_DAY.findAll(input).map { (it.groupValues[1] + it.groupValues[2]).toInt() }
        return Repeat.MONTHLY to days.filter { it in 1..31 }.toList()
    }
    if (has("year|yearly|tahun")) return Repeat.YEARLY to emptyList()
    // "hari minggu" is Sunday, while "setiap minggu" alone means every week.
    val text = input.replace(Regex("""\b(setiap|tiap) minggu\b""", RegexOption.IGNORE_CASE), "weekly")
    val days = WEEKDAYS.filter { Regex("""\b(${it.value})s?\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) }
    return when {
        days.isNotEmpty() -> Repeat.WEEKLY to days.keys.map { it.value }
        has("weekly|week") || text != input -> Repeat.WEEKLY to emptyList()
        else -> null
    }
}
