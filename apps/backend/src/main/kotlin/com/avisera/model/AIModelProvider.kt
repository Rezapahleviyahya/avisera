package com.avisera.model

import kotlinx.coroutines.flow.Flow

enum class AIRole { SYSTEM, USER, ASSISTANT }

data class AIMessage(val role: AIRole, val content: String)

/** [jsonSchema] constrains the reply to that shape. Only the Ollama provider supports it so far. */
data class AIRequest(val messages: List<AIMessage>, val model: String, val jsonSchema: Map<String, Any>? = null)

/** Business code depends on this interface, never on a specific AI vendor. */
interface AIModelProvider {
    val id: String

    /** Models the user may pick. The first is the default. */
    val models: List<String>

    /** Text fragments in the order the model produces them. Fails if the stream ends early. */
    fun stream(request: AIRequest): Flow<String>
}
