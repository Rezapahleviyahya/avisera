package com.avisera.conversation

import com.avisera.model.AIRole
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "conversations")
class Conversation(
    var title: String,
    @Id var id: UUID = UUID.randomUUID(),
    var createdAt: Instant = Instant.now(),
)

@Entity
@Table(name = "messages")
class Message(
    var conversationId: UUID,
    @Enumerated(EnumType.STRING) var role: AIRole,
    var content: String,
    var createdAt: Instant = Instant.now(),
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) var id: Long? = null,
)

interface ConversationRepository : JpaRepository<Conversation, UUID> {
    fun findAllByOrderByCreatedAtDesc(): List<Conversation>
}

interface MessageRepository : JpaRepository<Message, Long> {
    fun findByConversationIdOrderById(conversationId: UUID): List<Message>

    fun findTop20ByConversationIdOrderByIdDesc(conversationId: UUID): List<Message>
}
