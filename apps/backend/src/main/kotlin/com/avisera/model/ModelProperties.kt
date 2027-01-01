package com.avisera.model

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties("avisera.model")
data class ModelProperties(
    val defaultProvider: String,
    val ollama: Ollama,
    val cloud: Map<String, Cloud> = emptyMap(),
) {
    data class Ollama(val baseUrl: String, val models: List<String>, val contextLength: Int)

    data class Cloud(
        val baseUrl: String,
        val apiKey: String = "",
        val models: List<String> = emptyList(),
        /** Sent as reasoning_effort when set. Lower is faster. */
        val reasoningEffort: String = "",
    )
}
