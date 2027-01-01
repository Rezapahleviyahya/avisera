package com.avisera.conversation

import com.avisera.calendar.ScheduleReader
import com.avisera.finance.MoneyReader
import com.avisera.finance.MoneyReply
import com.avisera.model.ModelHttpException
import com.avisera.model.ModelRouter
import com.avisera.notes.NoteInput
import com.avisera.notes.NoteService
import com.avisera.project.ALL_PROJECTS
import com.avisera.project.ProjectAgent
import com.avisera.project.ProjectFiles
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import kotlinx.coroutines.runBlocking
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import java.util.UUID

private val MONEY = Regex("""/money(?:\s+(.*))?""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

private val SCHEDULE = Regex("""/schedule(?:\s+(.*))?""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val NOTE = Regex("""/note(?:\s+(.*))?""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

data class ChatRequest(
    @field:NotBlank @field:Size(max = 16_000) val message: String,
    val conversationId: UUID? = null,
    val provider: String? = null,
    val model: String? = null,
    val project: String? = null,
)

@RestController
@RequestMapping("/api/v1")
class ChatController(
    private val service: ConversationService,
    private val router: ModelRouter,
    private val money: MoneyReader,
    private val schedule: ScheduleReader,
    private val notes: NoteService,
    private val agent: ProjectAgent,
    private val projects: ProjectFiles,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @GetMapping("/providers")
    fun providers() = mapOf(
        "default" to router.defaultProvider,
        "available" to router.available.map { mapOf("id" to it.id, "models" to it.models) },
    )

    @GetMapping("/conversations")
    fun conversations() = service.list()

    @GetMapping("/conversations/{id}/messages")
    fun messages(@PathVariable id: UUID) = service.history(id)

    @DeleteMapping("/conversations/{id}")
    fun delete(@PathVariable id: UUID) = service.delete(id)

    /** Streams the reply as SSE events: conversation, delta (repeated), then done or error. */
    @PostMapping("/chat", produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
    fun chat(@Valid @RequestBody body: ChatRequest): SseEmitter {
        val input = body.message.trim()
        // Like other commands, /money is not stored in the chat, so it never reaches a cloud model.
        MONEY.matchEntire(input)?.let { return money(it.groupValues[1].trim()) }
        SCHEDULE.matchEntire(input)?.let { return schedule(it.groupValues[1].trim()) }
        NOTE.matchEntire(input)?.let { return note(it.groupValues[1].trim()) }
        service.command(body.conversationId, input)?.let { return reply(it) }
        val (provider, model) = try {
            router.select(body.provider, body.model)
        } catch (e: IllegalArgumentException) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, e.message)
        }
        val project = body.project?.takeIf { it.isNotEmpty() }
        if (project != null && project != ALL_PROJECTS && project !in projects.projects()) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown project")
        }
        val (conversationId, request) = service.addUserMessage(body.conversationId, body.message, model, provider.id == "ollama")
        val emitter = SseEmitter(10 * 60 * 1000L)
        fun send(event: String, data: Any) =
            emitter.send(SseEmitter.event().name(event).data(data, MediaType.APPLICATION_JSON))

        Thread.startVirtualThread {
            try {
                send("conversation", mapOf("id" to conversationId))
                val reply = StringBuilder()
                runBlocking {
                    if (project == null) {
                        provider.stream(request).collect {
                            reply.append(it)
                            send("delta", mapOf("text" to it))
                        }
                    } else {
                        // With tools the answer arrives in one piece, after the activity updates.
                        reply.append(agent.answer(provider, request, project) { send("activity", mapOf("text" to it)) })
                        send("delta", mapOf("text" to reply.toString()))
                    }
                }
                service.addAssistantMessage(conversationId, reply.toString())
                send("done", emptyMap<String, Any>())
                emitter.complete()
            } catch (e: Exception) {
                log.warn("Chat failed for conversation {}", conversationId, e)
                val message = when ((e as? ModelHttpException)?.status) {
                    429 -> "The quota or rate limit for this model is used up. Try another model or wait."
                    503 -> "This model is busy right now. Try again or pick another."
                    else -> "The model request failed. See the backend log."
                }
                runCatching { send("error", mapOf("message" to message)) }
                emitter.complete()
            }
        }
        return emitter
    }

    private fun money(input: String): SseEmitter {
        val result = try {
            money.read(input)
        } catch (e: Exception) {
            log.warn("Reading a money command failed", e)
            MoneyReply.Text("The local model request failed. Check that Ollama is running.")
        }
        return when (result) {
            is MoneyReply.Text -> reply(result.text)
            is MoneyReply.Proposal -> reply(result, "proposal")
        }
    }

    private fun schedule(input: String): SseEmitter {
        val event = try {
            if (input.isEmpty()) null else schedule.read(input)
        } catch (e: Exception) {
            log.warn("Reading a schedule command failed", e)
            return reply("The local model request failed. Check that Ollama is running.")
        }
        return if (event == null) {
            reply("I could not read that. Try for example: /schedule study AWS tomorrow 8pm")
        } else {
            reply(event, "eventProposal")
        }
    }

    private fun note(content: String): SseEmitter {
        if (content.isEmpty()) return reply("Write the note after /note.")
        notes.add(NoteInput(content))
        return reply("Saved to Notes.")
    }

    private fun reply(text: String) = reply(mapOf("text" to text), "delta")

    private fun reply(data: Any, event: String) = SseEmitter().apply {
        send(SseEmitter.event().name(event).data(data, MediaType.APPLICATION_JSON))
        send(SseEmitter.event().name("done").data(emptyMap<String, Any>(), MediaType.APPLICATION_JSON))
        complete()
    }
}
