package com.avisera.model

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import tools.jackson.databind.json.JsonMapper

/** Gemini, DeepSeek, Claude, OpenAI or any other server with the OpenAI chat completions API. */
class OpenAiCompatibleProvider(
    override val id: String,
    private val config: ModelProperties.Cloud,
    private val json: JsonMapper,
) : AIModelProvider {
    override val models = config.models

    override fun stream(request: AIRequest): Flow<String> = flow {
        val body = json.writeValueAsString(
            mapOf(
                "model" to request.model,
                "messages" to request.messages.map { mapOf("role" to it.role.name.lowercase(), "content" to it.content) },
                "stream" to true,
            ),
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
