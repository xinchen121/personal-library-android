package com.xinchen.personallibrary.feature.chat

import com.xinchen.personallibrary.data.GroundedAnswer
import com.xinchen.personallibrary.data.LayeredSemanticHit
import com.xinchen.personallibrary.data.LibraryRepository
import com.xinchen.personallibrary.data.ToolEvidence
import com.xinchen.personallibrary.infrastructure.local.AnswerSectionCitationEntity
import com.xinchen.personallibrary.infrastructure.local.MessageAnswerSectionEntity
import com.xinchen.personallibrary.infrastructure.local.MessageCitationEntity
import java.util.UUID

/**
 * Translates chat outcomes into the existing Room conversation contract.
 * It deliberately delegates active-conversation ownership and transactional writes
 * to [LibraryRepository] so this refactor does not alter persisted data or schema.
 */
class ChatHistoryRepository(private val libraryRepository: LibraryRepository) {
    suspend fun saveToolResponse(query: String, response: String, evidence: List<ToolEvidence>) {
        val assistantId = UUID.randomUUID().toString()
        libraryRepository.saveConversationExchange(
            libraryRepository.currentConversationId(),
            UUID.randomUUID().toString(),
            query,
            assistantId,
            response,
            ChatHistoryRecords.toolCitations(assistantId, evidence),
        )
    }

    suspend fun saveStructuredAgentResponse(query: String, answer: GroundedAnswer, evidence: List<ToolEvidence>) {
        val assistantId = UUID.randomUUID().toString()
        val record = ChatHistoryRecords.structuredFromToolEvidence(assistantId, answer, evidence)
        libraryRepository.saveConversationExchange(
            libraryRepository.currentConversationId(),
            UUID.randomUUID().toString(),
            query,
            assistantId,
            answer.answer,
            record.citations,
            record.sections,
            record.links,
        )
    }

    suspend fun saveGroundedRagResponse(query: String, answer: GroundedAnswer, selected: List<LayeredSemanticHit>) {
        val assistantId = UUID.randomUUID().toString()
        val record = ChatHistoryRecords.structuredFromRetrievedEvidence(assistantId, answer, selected)
        libraryRepository.saveConversationExchange(
            libraryRepository.currentConversationId(),
            UUID.randomUUID().toString(),
            query,
            assistantId,
            answer.answer,
            record.citations,
            record.sections,
            record.links,
        )
    }

    suspend fun saveLocalResponse(query: String, response: String, hit: LayeredSemanticHit? = null) {
        val assistantId = UUID.randomUUID().toString()
        libraryRepository.saveConversationExchange(
            libraryRepository.currentConversationId(),
            UUID.randomUUID().toString(),
            query,
            assistantId,
            response,
            ChatHistoryRecords.localCitations(assistantId, hit),
        )
    }

    suspend fun saveUserMessage(query: String) {
        libraryRepository.saveUserMessage(UUID.randomUUID().toString(), query)
    }

    suspend fun endConversation() = libraryRepository.endConversation()
}

internal data class StructuredChatRecord(
    val citations: List<MessageCitationEntity>,
    val sections: List<MessageAnswerSectionEntity>,
    val links: List<AnswerSectionCitationEntity>,
)

internal object ChatHistoryRecords {
    fun toolCitations(assistantId: String, evidence: List<ToolEvidence>): List<MessageCitationEntity> =
        evidence.take(MAX_CITATIONS).mapIndexed { index, item ->
            MessageCitationEntity(assistantId, "EVIDENCE:${item.ownerId}", "EVIDENCE", item.ownerId, "本地工具精确读取", index, item.bookTitle, item.chapterTitle, item.content)
        }

    fun localCitations(assistantId: String, hit: LayeredSemanticHit?): List<MessageCitationEntity> = hit?.let { item ->
        listOf(MessageCitationEntity(assistantId, "${item.ownerType}:${item.ownerId}", item.ownerType, item.ownerId, "本地高置信度直接命中", 0, item.bookTitle, item.chapterTitle, item.content))
    }.orEmpty()

    fun structuredFromToolEvidence(assistantId: String, answer: GroundedAnswer, evidence: List<ToolEvidence>): StructuredChatRecord {
        val byCitationId = evidence.associateBy { "EVIDENCE:${it.ownerId}" }
        return structuredRecord(assistantId, answer) { citationId, reason, ordinal ->
            byCitationId[citationId]?.let { item ->
                MessageCitationEntity(assistantId, citationId, "EVIDENCE", item.ownerId, reason, ordinal, item.bookTitle, item.chapterTitle, item.content)
            }
        }
    }

    fun structuredFromRetrievedEvidence(assistantId: String, answer: GroundedAnswer, selected: List<LayeredSemanticHit>): StructuredChatRecord {
        val byCitationId = selected.associateBy { "${it.ownerType}:${it.ownerId}" }
        return structuredRecord(assistantId, answer) { citationId, reason, ordinal ->
            byCitationId[citationId]?.let { hit ->
                MessageCitationEntity(assistantId, citationId, hit.ownerType, hit.ownerId, reason, ordinal, hit.bookTitle, hit.chapterTitle, hit.content)
            }
        }
    }

    private fun structuredRecord(
        assistantId: String,
        answer: GroundedAnswer,
        citation: (citationId: String, reason: String, ordinal: Int) -> MessageCitationEntity?,
    ): StructuredChatRecord {
        val citations = answer.citations.mapIndexedNotNull { index, item -> citation(item.citationId, item.reason, index) }
        val sections = buildList {
            answer.keyPoints.forEachIndexed { index, point -> add(MessageAnswerSectionEntity(assistantId, "KEY_POINT", index, point.statement)) }
            answer.counterEvidence.forEachIndexed { index, point -> add(MessageAnswerSectionEntity(assistantId, "COUNTER_EVIDENCE", index, point.statement)) }
            add(MessageAnswerSectionEntity(assistantId, "RESPONSE_MODE", 0, answer.responseMode))
            if (answer.uncertainty.isNotBlank()) add(MessageAnswerSectionEntity(assistantId, "UNCERTAINTY", 0, answer.uncertainty))
        }
        val links = buildList {
            answer.keyPoints.forEachIndexed { index, point -> point.citations.forEach { add(AnswerSectionCitationEntity(assistantId, "KEY_POINT", index, it.citationId)) } }
            answer.counterEvidence.forEachIndexed { index, point -> point.citations.forEach { add(AnswerSectionCitationEntity(assistantId, "COUNTER_EVIDENCE", index, it.citationId)) } }
        }
        return StructuredChatRecord(citations, sections, links)
    }

    private const val MAX_CITATIONS = 16
}
