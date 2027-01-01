package com.avisera.memory

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

// Characters of memory added to a request. A local model has a far smaller context window.
private const val LOCAL_BUDGET = 12_000
private const val CLOUD_BUDGET = 100_000

@Service
class MemoryService(private val memories: MemoryRepository) {
    fun list(): List<Memory> = memories.findAllByOrderByIdDesc()

    fun delete(id: Long) = memories.deleteById(id)

    fun rememberFact(text: String, localOnly: Boolean): String {
        val same = memories.findByContent(text)
        same.forEach { it.localOnly = localOnly }
        memories.saveAll(same.ifEmpty { listOf(Memory(text, localOnly)) })
        return confirmation(text.length, localOnly)
    }

    /** Saving the same chat again replaces its earlier copy. */
    @Transactional
    fun rememberChat(conversationId: UUID, transcript: String, localOnly: Boolean): String {
        memories.deleteByConversationId(conversationId)
        memories.save(Memory(transcript, localOnly, conversationId))
        return confirmation(transcript.length, localOnly)
    }

    /** Newest memories first, until the budget is used up. */
    fun forPrompt(local: Boolean, currentConversation: UUID): String? {
        var left = if (local) LOCAL_BUDGET else CLOUD_BUDGET
        val picked = mutableListOf<String>()
        for (memory in list()) {
            if (left <= 0) break
            if ((memory.localOnly && !local) || memory.conversationId == currentConversation) continue
            val text = memory.content.takeLast(left)
            picked += text
            left -= text.length
        }
        return picked.takeIf { it.isNotEmpty() }?.joinToString("\n---\n")
    }

    private fun confirmation(length: Int, localOnly: Boolean): String {
        val scope = if (localOnly) "Only the local model will see it." else "Every model you use will see it."
        val total = list().sumOf { it.content.length }
        val warning = if (total <= LOCAL_BUDGET) "" else
            " Saved memory is now $total characters; the local model reads only the newest $LOCAL_BUDGET."
        return "Saved to memory ($length characters). $scope$warning"
    }
}
