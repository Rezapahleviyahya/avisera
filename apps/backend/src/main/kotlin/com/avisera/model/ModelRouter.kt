package com.avisera.model

import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper

data class ModelSelection(val provider: AIModelProvider, val model: String)

@Component
class ModelRouter(ollama: OllamaProvider, private val properties: ModelProperties, json: JsonMapper) {
    private val byId: Map<String, AIModelProvider> = buildList {
        add(ollama)
        properties.cloud
            .filterValues { it.apiKey.isNotBlank() && it.models.isNotEmpty() }
            .forEach { (id, config) -> add(OpenAiCompatibleProvider(id, config, json)) }
    }.associateBy { it.id }

    init {
        require(properties.defaultProvider in byId) {
            "Default model provider '${properties.defaultProvider}' is not configured. Available: ${byId.keys}"
        }
    }

    val available: Collection<AIModelProvider> get() = byId.values
    val defaultProvider: String get() = properties.defaultProvider

    // Only explicit selection for now. Routing by task and data sensitivity comes with the agents.
    fun select(providerId: String?, model: String?): ModelSelection {
        val provider = requireNotNull(byId[providerId ?: defaultProvider]) { "Unknown model provider '$providerId'" }
        val selected = model ?: provider.models.first()
        require(selected in provider.models) { "Model '$selected' is not configured for '${provider.id}'" }
        return ModelSelection(provider, selected)
    }
}
