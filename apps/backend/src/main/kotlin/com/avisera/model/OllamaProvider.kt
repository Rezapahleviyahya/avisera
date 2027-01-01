package com.avisera.model

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper

@Component
class OllamaProvider(properties: ModelProperties, private val json: JsonMapper) : AIModelProvider {
    private val config = properties.ollama
    override val id = "ollama"
    override val models = config.models

    /** Asks the default local model for JSON matching [schema]. */
    fun extract(instructions: String, input: String, schema: Map<String, Any>): JsonNode {
        val messages = listOf(AIMessage(AIRole.SYSTEM, instructions), AIMessage(AIRole.USER, input))
        val reply = runBlocking { stream(AIRequest(messages, models.first(), schema)).toList() }
        return json.readTree(reply.joinToString(""))
    }

    private fun message(message: AIMessage): Any = message.raw ?: buildMap {
        put("role", message.role.name.lowercase())
        put("content", message.content)
        message.toolCall?.let { put("tool_name", it.name) }
    }

    override suspend fun complete(request: AIRequest, tools: List<AITool>): AIReply {
        val body = json.writeValueAsString(
            buildMap {
                put("model", request.model)
                put("messages", request.messages.map(::message))
                put("stream", false)
                put("think", false)
                put("options", mapOf("num_ctx" to config.contextLength))
                if (tools.isNotEmpty()) put("tools", tools.toApi())
            },
        )
        val reply = json.readTree(postForLines("${config.baseUrl}/api/chat", body).toList().joinToString(""))
        check(!reply.has("error")) { "Ollama error: ${reply.path("error").asString("")}" }
        val message = reply.path("message")
        val calls = message.path("tool_calls").mapIndexed { index, call ->
            val function = call.path("function")
            AIToolCall("call-$index", function.path("name").asString(""), function.path("arguments"))
        }
        return AIReply(message.path("content").asString(""), calls, message)
    }

    override fun stream(request: AIRequest): Flow<String> = flow {
        val body = json.writeValueAsString(
            mapOf(
                "model" to request.model,
                "messages" to request.messages.map(::message),
                "stream" to true,
                "think" to false, // otherwise the chat stays blank while the model reasons
                "options" to mapOf("num_ctx" to config.contextLength),
            ) + (request.jsonSchema?.let { mapOf("format" to it) } ?: emptyMap()),
        )
        var done = false
        postForLines("${config.baseUrl}/api/chat", body).collect { line ->
            val chunk = json.readTree(line)
            check(!chunk.has("error")) { "Ollama error: ${chunk.path("error").asString("")}" }
            val text = chunk.path("message").path("content").asString("")
            if (text.isNotEmpty()) emit(text)
            if (chunk.path("done").asBoolean(false)) done = true
        }
        check(done) { "Ollama stream ended before the reply was complete" }
    }
}
