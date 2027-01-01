package com.avisera.calendar

import com.avisera.finance.today
import com.fasterxml.jackson.annotation.JsonFormat
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

data class EventInput(
    @field:NotBlank @field:Size(max = 200) val title: String,
    val date: LocalDate,
    @field:JsonFormat(pattern = "HH:mm") val time: LocalTime? = null,
    @field:Size(max = 5_000) val description: String = "",
    val repeat: Repeat = Repeat.NONE,
    /** Empty means the weekday, day or date of [date]. */
    @field:Size(max = 60) val repeatDays: List<Int> = emptyList(),
    val repeatUntil: LocalDate? = null,
)

data class Event(
    val id: Long,
    val title: String,
    val date: LocalDate,
    @field:JsonFormat(pattern = "HH:mm") val time: LocalTime?,
    val description: String,
    /** Set when this entry is a note's reminder. It is edited on the note, and [id] is then the note's id. */
    val noteId: Long?,
    /** For a repeating event [date] is this occurrence and [startDate] the first day of the series. */
    val startDate: LocalDate,
    val repeat: Repeat,
    val repeatDays: List<Int>,
    val repeatUntil: LocalDate?,
)

data class MonthView(val month: String, val today: LocalDate, val events: List<Event>)

@Service
class CalendarService(private val db: JdbcClient) {
    fun month(month: YearMonth): MonthView {
        // Note reminders are read from the notes themselves, so the two can never disagree.
        val rows = db.sql(
            """
            SELECT id, title, event_date, start_time, description, NULL::bigint AS note_id,
                   repeat, repeat_days, repeat_until FROM calendar_events
            WHERE event_date <= :to AND CASE WHEN repeat = 'NONE' THEN event_date >= :from
                  ELSE repeat_until IS NULL OR repeat_until >= :from END
            UNION ALL
            SELECT id, left(split_part(content, E'\n', 1), 200), remind_date, remind_time, '', id,
                   'NONE', '', NULL FROM notes
            WHERE remind_date BETWEEN :from AND :to
            """,
        ).param("from", month.atDay(1)).param("to", month.atEndOfMonth()).query { rs, _ ->
            val start = rs.getDate("event_date").toLocalDate()
            Event(
                rs.getLong("id"), rs.getString("title"), start,
                rs.getTime("start_time")?.toLocalTime(), rs.getString("description"),
                rs.getObject("note_id") as Long?, start, Repeat.valueOf(rs.getString("repeat")),
                rs.getString("repeat_days").split(',').mapNotNull { it.toIntOrNull() },
                rs.getDate("repeat_until")?.toLocalDate(),
            )
        }.list()
        val events = (1..month.lengthOfMonth()).flatMap { number ->
            val day = month.atDay(number)
            rows.filter { it.repeat.occursOn(day, it.startDate, it.repeatUntil, it.repeatDays) }
                .map { it.copy(date = day) }
                .sortedWith(compareBy<Event, LocalTime?>(nullsFirst()) { it.time }.thenBy { it.id })
        }
        return MonthView(month.toString(), today(), events)
    }

    fun add(event: EventInput) {
        db.sql(
            """
            INSERT INTO calendar_events (title, event_date, start_time, description, repeat, repeat_days, repeat_until)
            VALUES (:title, :date, :time, :description, :repeat, :days, :until)
            """,
        ).params(values(event)).update()
    }

    fun update(id: Long, event: EventInput) {
        val changed = db.sql(
            """
            UPDATE calendar_events SET title = :title, event_date = :date, start_time = :time,
                description = :description, repeat = :repeat, repeat_days = :days, repeat_until = :until
            WHERE id = :id
            """,
        ).params(values(event) + ("id" to id)).update()
        if (changed == 0) throw ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found")
    }

    private fun values(event: EventInput): Map<String, Any?> {
        fun require(valid: Boolean, message: String) {
            if (!valid) throw ResponseStatusException(HttpStatus.BAD_REQUEST, message)
        }
        val repeats = event.repeat != Repeat.NONE
        val days = if (event.repeat == Repeat.NONE || event.repeat == Repeat.DAILY) {
            emptyList()
        } else {
            event.repeatDays.ifEmpty { listOfNotNull(event.repeat.key(event.date)) }.distinct().sorted()
        }
        require(days.all { event.repeat.isValidDay(it) }, "Invalid repeat day")
        val until = event.repeatUntil.takeIf { repeats }
        require(until == null || until >= event.date, "The end date is before the start date")
        return mapOf(
            "title" to event.title.trim(), "date" to event.date, "time" to event.time,
            "description" to event.description, "repeat" to event.repeat.name,
            "days" to days.joinToString(","), "until" to until,
        )
    }

    fun delete(id: Long) {
        db.sql("DELETE FROM calendar_events WHERE id = ?").param(id).update()
    }
}

@RestController
@RequestMapping("/api/v1/events")
class CalendarController(private val service: CalendarService) {
    @GetMapping
    fun month(@RequestParam(required = false) month: YearMonth?) = service.month(month ?: YearMonth.from(today()))

    @PostMapping
    fun add(@Valid @RequestBody body: EventInput) = service.add(body)

    @PutMapping("/{id}")
    fun update(@PathVariable id: Long, @Valid @RequestBody body: EventInput) = service.update(id, body)

    @DeleteMapping("/{id}")
    fun delete(@PathVariable id: Long) = service.delete(id)
}
