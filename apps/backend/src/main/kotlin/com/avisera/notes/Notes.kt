package com.avisera.notes

import com.fasterxml.jackson.annotation.JsonFormat
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import org.springframework.dao.DuplicateKeyException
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
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import java.time.LocalDate
import java.time.LocalTime

data class Note(
    val id: Long,
    val content: String,
    val remindDate: LocalDate?,
    @field:JsonFormat(pattern = "HH:mm") val remindTime: LocalTime?,
    /** Set for a daily journal entry; there is at most one per day. */
    val journalDate: LocalDate?,
)

data class NoteInput(
    @field:NotBlank @field:Size(max = 50_000) val content: String,
    val remindDate: LocalDate? = null,
    @field:JsonFormat(pattern = "HH:mm") val remindTime: LocalTime? = null,
    val journalDate: LocalDate? = null,
)

@Service
class NoteService(private val db: JdbcClient) {
    fun list(): List<Note> = db.sql("SELECT * FROM notes ORDER BY updated_at DESC, id DESC")
        .query { rs, _ ->
            Note(
                rs.getLong("id"), rs.getString("content"), rs.getDate("remind_date")?.toLocalDate(),
                rs.getTime("remind_time")?.toLocalTime(), rs.getDate("journal_date")?.toLocalDate(),
            )
        }.list()

    fun add(note: NoteInput) = save(note) {
        db.sql("INSERT INTO notes (content, remind_date, remind_time, journal_date) VALUES (?, ?, ?, ?)")
            .param(note.content).param(note.remindDate).param(note.remindTime).param(note.journalDate).update()
    }

    fun update(id: Long, note: NoteInput) = save(note) {
        val changed = db.sql(
            "UPDATE notes SET content = ?, remind_date = ?, remind_time = ?, journal_date = ?, updated_at = now() WHERE id = ?",
        ).param(note.content).param(note.remindDate).param(note.remindTime).param(note.journalDate).param(id).update()
        if (changed == 0) throw ResponseStatusException(HttpStatus.NOT_FOUND, "Note not found")
    }

    private fun save(note: NoteInput, write: () -> Unit) {
        if (note.remindTime != null && note.remindDate == null) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "A reminder time needs a date")
        }
        try {
            write()
        } catch (e: DuplicateKeyException) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "There is already a journal entry for this day", e)
        }
    }

    fun delete(id: Long) {
        db.sql("DELETE FROM notes WHERE id = ?").param(id).update()
    }
}

@RestController
@RequestMapping("/api/v1/notes")
class NoteController(private val service: NoteService) {
    @GetMapping
    fun list() = service.list()

    @PostMapping
    fun add(@Valid @RequestBody body: NoteInput) = service.add(body)

    @PutMapping("/{id}")
    fun update(@PathVariable id: Long, @Valid @RequestBody body: NoteInput) = service.update(id, body)

    @DeleteMapping("/{id}")
    fun delete(@PathVariable id: Long) = service.delete(id)
}
