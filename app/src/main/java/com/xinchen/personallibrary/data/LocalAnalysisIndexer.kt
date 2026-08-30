package com.xinchen.personallibrary.data

import com.xinchen.personallibrary.infrastructure.local.CognitiveEvidenceEntity
import com.xinchen.personallibrary.infrastructure.local.CognitiveRecordEntity
import com.xinchen.personallibrary.infrastructure.local.EvidenceChunkEntity
import com.xinchen.personallibrary.infrastructure.local.LibraryDao
import java.security.MessageDigest

class LocalAnalysisIndexer(private val dao: LibraryDao) {
    companion object {
        const val CHUNK_VERSION = "evidence-v4-timeline-160-overlap40"
        private const val MAX_LENGTH = 160
        private const val OVERLAP = 40
    }

    private data class Draft(
        val evidence: EvidenceChunkEntity,
        val layer: String? = null,
        val authorType: String? = null,
        val cognitiveContent: String? = null,
    )

    suspend fun rebuild(): Int {
        val books = dao.getAllBooks().associateBy { it.id }
        val drafts = buildList {
            ToolKnowledgeCatalog.entries.forEach { tool ->
                add(
                    Draft(
                        evidence(
                            sourceType = "tool_doc",
                            sourceId = tool.id,
                            bookId = null,
                            bookTitle = "系统工具说明",
                            chapterTitle = tool.name,
                            content = tool.description,
                            createdAt = 0,
                        )
                    )
                )
            }
            dao.getAllHighlights().forEach { item ->
                split(item.text).forEachIndexed { index, text ->
                    val bookTitle = books[item.bookId]?.title.orEmpty()
                    val evidence = evidence("highlight", "${item.id}:$index", item.bookId, bookTitle, item.chapterTitle, text, item.createdAt)
                    add(Draft(evidence, "FACT", "IMPORTED", listOf(bookTitle.takeIf(String::isNotBlank)?.let { "《$it》中写道" }, text).filterNotNull().joinToString("：")))
                }
            }
            dao.getAllReflections().forEach { item ->
                split(item.content).forEachIndexed { index, text ->
                    val bookTitle = books[item.bookId]?.title.orEmpty()
                    add(Draft(evidence("reflection", "${item.id}:$index", item.bookId, bookTitle, item.chapterTitle, text, item.createdAt), "OPINION", "USER", text))
                }
            }
            dao.getAllThoughts().forEach { item ->
                split(item.content).forEachIndexed { index, text ->
                    add(Draft(evidence("thought", "${item.id}:$index", null, item.source, item.mood, text, item.createdAt / 1000), "OPINION", "USER", text))
                }
            }
            dao.getAllConversationMessages().forEach { message ->
                split(message.content).forEachIndexed { index, text ->
                    val isUser = message.role == "USER"
                    add(
                        Draft(
                            evidence(if (isUser) "conversation_message" else "assistant_message", "${message.id}:$index", null, "AI对话", "", text, message.createdAt),
                            layer = if (isUser) "OPINION" else "INFERENCE",
                            authorType = if (isUser) "USER" else "AI",
                            cognitiveContent = text,
                        )
                    )
                }
            }
            dao.getAllConversationSummaries().forEach { summary ->
                val content = listOf(summary.summary, summary.keyPoints, summary.openItems).filter(String::isNotBlank).joinToString("\n")
                add(Draft(evidence("conversation_summary", summary.conversationId, null, "对话摘要", summary.title, content, summary.createdAt)))
            }
            dao.getTopicFindings().forEach { finding ->
                val monthLabel = Regex("(\\d{4})-(\\d{2})").find(finding.yearMonth)?.let { m -> "${m.groupValues[1]}年${m.groupValues[2].toInt()}月" } ?: finding.yearMonth
                add(
                    Draft(
                        evidence("timeline_finding", finding.findingId, null, "思想时间轴", finding.yearMonth, "$monthLabel：${finding.content}", finding.startAt),
                    )
                )
            }
        }

        val storedEvidence = mergeEvidence(drafts.map(Draft::evidence))
        val evidenceByKey = storedEvidence.associateBy { it.sourceType to it.sourceId }
        val records = drafts.mapNotNull { draft ->
            val layer = draft.layer ?: return@mapNotNull null
            val authorType = draft.authorType ?: return@mapNotNull null
            val cognitiveContent = draft.cognitiveContent ?: return@mapNotNull null
            val sourceKey = draft.evidence.sourceType to draft.evidence.sourceId
            val recordId = "${layer.lowercase()}:${draft.evidence.sourceType}:${draft.evidence.sourceId}"
            CognitiveRecordEntity(
                id = recordId,
                layer = layer,
                content = cognitiveContent,
                normalizedContent = normalize(cognitiveContent),
                contentHash = hash(normalize(cognitiveContent)),
                status = if (layer == "INFERENCE") "PENDING" else "CONFIRMED",
                authorType = authorType,
                sourceType = draft.evidence.sourceType,
                confidence = 1f,
                createdAt = draft.evidence.createdAt,
            ) to requireNotNull(evidenceByKey[sourceKey]).id
        }
        mergeCognitiveRecords(records.map { it.first })
        dao.clearCognitiveEvidence()
        if (records.isNotEmpty()) dao.insertCognitiveEvidence(records.map { (record, evidenceId) -> CognitiveEvidenceEntity(record.id, evidenceId) })
        return storedEvidence.size
    }

    private suspend fun mergeEvidence(items: List<EvidenceChunkEntity>): List<EvidenceChunkEntity> {
        val existing = dao.getAllEvidenceChunks().associateBy { it.sourceType to it.sourceId }
        val incomingKeys = items.mapTo(hashSetOf()) { it.sourceType to it.sourceId }
        val obsolete = existing.filterKeys { it !in incomingKeys }.values
        if (obsolete.isNotEmpty()) {
            dao.deleteEmbeddings("EVIDENCE", obsolete.map { it.id.toString() })
            dao.deleteEvidenceChunks(obsolete.map(EvidenceChunkEntity::id))
        }
        return items.map { incoming ->
            val previous = existing[incoming.sourceType to incoming.sourceId]
            if (previous != null && previous.contentHash != incoming.contentHash) dao.deleteEmbeddings("EVIDENCE", listOf(previous.id.toString()))
            val candidate = incoming.copy(id = previous?.id ?: 0)
            candidate.copy(id = dao.upsertEvidenceChunk(candidate))
        }
    }

    private suspend fun mergeCognitiveRecords(items: List<CognitiveRecordEntity>) {
        val existing = dao.getAllCognitiveRecords().associateBy(CognitiveRecordEntity::id)
        val incomingIds = items.mapTo(hashSetOf(), CognitiveRecordEntity::id)
        val obsolete = existing.keys.filter { it !in incomingIds }
        if (obsolete.isNotEmpty()) {
            dao.deleteEmbeddings("COGNITIVE", obsolete)
            dao.deleteCognitiveRecords(obsolete)
        }
        val merged = items.map { incoming ->
            val previous = existing[incoming.id]
            if (previous != null && previous.contentHash != incoming.contentHash) dao.deleteEmbeddings("COGNITIVE", listOf(previous.id))
            incoming.copy(updatedAt = if (previous?.contentHash == incoming.contentHash) previous.updatedAt else System.currentTimeMillis())
        }
        if (merged.isNotEmpty()) dao.upsertCognitiveRecords(merged)
    }

    private fun evidence(sourceType: String, sourceId: String, bookId: String?, bookTitle: String, chapterTitle: String, content: String, createdAt: Long): EvidenceChunkEntity {
        val normalized = normalize(content)
        return EvidenceChunkEntity(sourceType = sourceType, sourceId = sourceId, bookId = bookId, bookTitle = bookTitle, chapterTitle = chapterTitle, content = content, normalizedContent = normalized, contentHash = hash(normalized), chunkVersion = CHUNK_VERSION, createdAt = createdAt)
    }

    private fun normalize(value: String): String = value.replace(Regex("[\\s\\u00A0]+"), " ").trim()

    internal fun split(value: String): List<String> {
        val clean = normalize(value)
        if (clean.isBlank()) return emptyList()
        if (clean.length <= MAX_LENGTH) return listOf(clean)
        val result = mutableListOf<String>()
        var start = 0
        while (start < clean.length) {
            val hardEnd = minOf(start + MAX_LENGTH, clean.length)
            val end = if (hardEnd == clean.length) hardEnd else findSentenceBoundary(clean, start, hardEnd)
            result += clean.substring(start, end).trim()
            if (end == clean.length) break
            start = maxOf(start + 1, end - OVERLAP)
        }
        return result.filter(String::isNotBlank)
    }

    private fun findSentenceBoundary(text: String, start: Int, hardEnd: Int): Int {
        val minimum = start + (MAX_LENGTH * 2 / 3)
        for (index in hardEnd - 1 downTo minimum) if (text[index] in "。！？；.!?;") return index + 1
        return hardEnd
    }

    private fun hash(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray())
        .joinToString("") { "%02x".format(it) }
}
