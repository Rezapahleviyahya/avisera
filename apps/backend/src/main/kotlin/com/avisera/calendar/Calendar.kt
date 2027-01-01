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
)

data class Event(
    val id: Long,
    val title: String,
    val date: LocalDate,
    @field:JsonFormat(pattern = "HH:mm") val time: LocalTime?,
    val description: String,
    /** Set when this entry is a note's reminder. It is edited on the note, and [id] is then the note's id. */
    val noteId: Long?,
)

data class MonthView(val month: String, val today: LocalDate, val events: List<Event>)

@Service
class CalendarService(private val db: JdbcClient) {
    fun month(month: YearMonth): MonthView {
        // Note reminders are read from the notes themselves, so the two can never disagree.
        val events = db.sql(
            """
            SELECT id, title, event_date, start_time, description, NULL::bigint AS note_id FROM calendar_events
            WHERE event_date BETWEEN :from AND :to
            UNION ALL
            SELECT id, left(split_part(content, E'\n', 1), 200), remind_date, remind_time, '', id FROM notes
            WHERE remind_date BETWEEN :from AND :to
            ORDER BY event_date, start_time NULLS FIRST, id
            """,
        ).param("from", month.atDay(1)).param("to", month.atEndOfMonth()).query { rs, _ ->
            Event(
                rs.getLong("id"), rs.getString("title"), rs.getDate("event_date").toLocalDate(),
                rs.getTime("start_time")?.toLocalTime(), rs.getString("description"),
                rs.getObject("note_id") as Long?,
            )
        }.list()
        return MonthView(month.toString(), today(), events)
    }

    fun add(event: EventInput) {
        db.sql("INSERT INTO calendar_events (title, event_date, start_time, description) VALUES (?, ?, ?, ?)")
            .param(event.title.trim()).param(event.date).param(event.time).param(event.description).update()
    }

    fun update(id: Long, event: EventInput) {
        val changed = db.sql("UPDATE calendar_events SET title = ?, event_date = ?, start_time = ?, description = ? WHERE id = ?")
            .param(event.title.trim()).param(event.date).param(event.time).param(event.description).param(id).update()
        if (changed == 0) throw ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found")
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
