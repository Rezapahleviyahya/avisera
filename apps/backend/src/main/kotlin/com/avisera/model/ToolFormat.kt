package com.avisera.model

/** The tool declaration format shared by Ollama and OpenAI-compatible APIs. */
fun List<AITool>.toApi() = map {
    mapOf("type" to "function", "function" to mapOf("name" to it.name, "description" to it.description, "parameters" to it.parameters))
}
