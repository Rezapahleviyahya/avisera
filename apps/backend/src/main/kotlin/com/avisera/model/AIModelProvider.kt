package com.avisera.model

import kotlinx.coroutines.flow.Flow
import tools.jackson.databind.JsonNode

enum class AIRole { SYSTEM, USER, ASSISTANT, TOOL }

data class AIMessage(
    val role: AIRole,
    val content: String,
    /** For a tool result: the call it answers. */
    val toolCall: AIToolCall? = null,
    /** A model's tool request, kept exactly as received. Gemini rejects it if anything is dropped. */
    val raw: JsonNode? = null,
    /** Pictures as data URLs. Only OpenAI-compatible providers send them so far. */
    val images: List<String> = emptyList(),
)

data class AITool(val name: String, val description: String, val parameters: Map<String, Any>)

data class AIToolCall(val id: String, val name: String, val arguments: JsonNode)

data class AIReply(val text: String, val toolCalls: List<AIToolCall>, val message: JsonNode)

/** [jsonSchema] constrains the reply to that shape. Only the Ollama provider supports it so far. */
data class AIRequest(val messages: List<AIMessage>, val model: String, val jsonSchema: Map<String, Any>? = null)

/** Business code depends on this interface, never on a specific AI vendor. */
interface AIModelProvider {
    val id: String

    /** Models the user may pick. The first is the default. */
    val models: List<String>

    /** Text fragments in the order the model produces them. Fails if the stream ends early. */
    fun stream(request: AIRequest): Flow<String>

    /** One complete reply, which either answers or asks for tools to be run. */
    suspend fun complete(request: AIRequest, tools: List<AITool>): AIReply
}
