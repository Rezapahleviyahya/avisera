package com.avisera.memory

import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "memories")
class Memory(
    var content: String,
    var localOnly: Boolean,
    var conversationId: UUID? = null,
    var createdAt: Instant = Instant.now(),
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) var id: Long? = null,
)

interface MemoryRepository : JpaRepository<Memory, Long> {
    fun findAllByOrderByIdDesc(): List<Memory>

    fun findByContent(content: String): List<Memory>

    fun deleteByConversationId(conversationId: UUID)
}
