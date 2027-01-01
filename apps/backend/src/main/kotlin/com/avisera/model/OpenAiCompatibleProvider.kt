package com.avisera.model

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import tools.jackson.databind.json.JsonMapper

/** Gemini, DeepSeek, Claude, OpenAI or any other server with the OpenAI chat completions API. */
class OpenAiCompatibleProvider(
    override val id: String,
    private val config: ModelProperties.Cloud,
    private val json: JsonMapper,
) : AIModelProvider {
    override val models = config.models

    private fun message(message: AIMessage): Any = message.raw ?: buildMap {
        put("role", message.role.name.lowercase())
        if (message.images.isEmpty()) {
            put("content", message.content)
        } else {
            val text = listOf(mapOf("type" to "text", "text" to message.content))
            put("content", text + message.images.map { mapOf("type" to "image_url", "image_url" to mapOf("url" to it)) })
        }
        message.toolCall?.let { put("tool_call_id", it.id) }
    }

    override suspend fun complete(request: AIRequest, tools: List<AITool>): AIReply {
        val body = json.writeValueAsString(
            buildMap {
                put("model", request.model)
                put("messages", request.messages.map(::message))
                if (config.reasoningEffort.isNotEmpty()) put("reasoning_effort", config.reasoningEffort)
                if (tools.isNotEmpty()) put("tools", tools.toApi())
            },
        )
        val auth = mapOf("Authorization" to "Bearer ${config.apiKey}")
        val reply = json.readTree(postForLines("${config.baseUrl}/chat/completions", body, auth).toList().joinToString("\n"))
        val message = reply.path("choices").path(0).path("message")
        check(message.isObject) { "Model server returned no message" }
        val calls = message.path("tool_calls").mapIndexed { _, call ->
            val function = call.path("function")
            AIToolCall(
                call.path("id").asString(""),
                function.path("name").asString(""),
                json.readTree(function.path("arguments").asString("").ifBlank { "{}" }),
            )
        }
        return AIReply(message.path("content").asString(""), calls, message)
    }

    override fun stream(request: AIRequest): Flow<String> = flow {
        val body = json.writeValueAsString(
            buildMap {
                put("model", request.model)
                put("messages", request.messages.map(::message))
                put("stream", true)
                if (config.reasoningEffort.isNotEmpty()) put("reasoning_effort", config.reasoningEffort)
            },
        )
        var done = false
        val auth = mapOf("Authorization" to "Bearer ${config.apiKey}")
        postForLines("${config.baseUrl}/chat/completions", body, auth).collect { line ->
            if (!line.startsWith("data:")) return@collect
            val data = line.removePrefix("data:").trim()
            if (data == "[DONE]") {
                done = true
                return@collect
            }
            val chunk = json.readTree(data)
            check(!chunk.has("error")) { "Model server reported an error in the stream" }
            val choice = chunk.path("choices").path(0)
            // Some servers mark the end only with finish_reason, without [DONE].
            if (choice.path("finish_reason").isString) done = true
            val text = choice.path("delta").path("content").asString("")
            if (text.isNotEmpty()) emit(text)
        }
        check(done) { "Model stream ended before the reply was complete" }
    }
}
