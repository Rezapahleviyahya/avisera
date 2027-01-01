package com.avisera.calendar

import com.avisera.finance.today
import com.avisera.model.OllamaProvider
import org.springframework.stereotype.Service
import java.time.LocalDate
import java.time.LocalTime

private val RELATIVE_DAYS = listOf(
    Regex("""\b(day after tomorrow|lusa)\b""", RegexOption.IGNORE_CASE) to 2L,
    Regex("""\b(tomorrow|besok)\b""", RegexOption.IGNORE_CASE) to 1L,
    Regex("""\b(today|tonight|this (morning|afternoon|evening)|hari ini|nanti (siang|sore|malam))\b""", RegexOption.IGNORE_CASE) to 0L,
)

/** Common relative words are resolved here because a small model often gets them wrong. */
fun relativeDate(input: String, today: LocalDate): LocalDate? =
    RELATIVE_DAYS.firstOrNull { (words, _) -> words.containsMatchIn(input) }?.let { today.plusDays(it.second) }

/** Turns "/schedule study AWS tomorrow 8pm" into a proposed event. Uses only the local model. */
@Service
class ScheduleReader(private val model: OllamaProvider) {
    /** Null when the text has no usable title or date. */
    fun read(input: String): EventInput? {
        val text = mapOf("type" to "string")
        val schema = mapOf(
            "type" to "object",
            "properties" to mapOf("title" to text, "date" to text, "time" to text),
            "required" to listOf("title", "date", "time"),
        )
        val answer = model.extract(prompt(), input, schema)
        val title = answer.path("title").asString("").trim().take(200)
        val repeat = repeatIn(input)
        // A daily, weekly or "on the 5th" series starts now; the model's date would delay it.
        val startsNow = repeat != null && (repeat.first == Repeat.DAILY || repeat.first == Repeat.WEEKLY || repeat.second.isNotEmpty())
        val date = relativeDate(input, today()) ?: today().takeIf { startsNow }
            ?: runCatching { LocalDate.parse(answer.path("date").asString("")) }.getOrNull()
        val time = runCatching { LocalTime.parse(answer.path("time").asString("")) }.getOrNull()
        return if (title.isEmpty() || date == null) null else EventInput(title, date, time, repeat = repeat?.first ?: Repeat.NONE, repeatDays = repeat?.second.orEmpty())
    }

    private fun prompt(): String {
        // A small model is poor at date arithmetic, so give it the dates to pick from.
        val days = (0L..14L).joinToString("\n") {
            val day = today().plusDays(it)
            val label = when (it) {
                0L -> " (today, tonight, this evening, hari ini, nanti malam)"
                1L -> " (tomorrow, besok)"
                2L -> " (lusa)"
                else -> ""
            }
            "$day ${day.dayOfWeek}$label"
        }
        return """
            You extract one calendar event from the user's message. It may be in English or Indonesian.
            title: what the event is, without the date and time.
            date: YYYY-MM-DD. Use today if the message gives no date.
            time: 24-hour HH:mm, or empty if none is given. "jam 8 malam" is 20:00.
            Upcoming dates:
        """.trimIndent() + "\n" + days
    }
}
