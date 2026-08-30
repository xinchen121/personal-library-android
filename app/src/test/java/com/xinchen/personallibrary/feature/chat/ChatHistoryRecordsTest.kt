package com.xinchen.personallibrary.feature.chat

import com.xinchen.personallibrary.data.AnswerCitation
import com.xinchen.personallibrary.data.AnswerPoint
import com.xinchen.personallibrary.data.GroundedAnswer
import com.xinchen.personallibrary.data.LayeredSemanticHit
import com.xinchen.personallibrary.data.ToolEvidence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatHistoryRecordsTest {
    @Test fun tool_records_limit_citations_and_keep_evidence_owners() {
        val evidence = (1..20).map { ToolEvidence("$it", "书$it", "", "证据$it") }
        val citations = ChatHistoryRecords.toolCitations("assistant", evidence)

        assertEquals(16, citations.size)
        assertEquals("EVIDENCE:1", citations.first().citationId)
        assertEquals("16", citations.last().ownerId)
    }

    @Test fun structured_rag_omits_model_invented_citation_ids() {
        val answer = GroundedAnswer(
            directAnswer = "回答",
            keyPoints = listOf(AnswerPoint("结论", listOf(AnswerCitation("EVIDENCE:1", "支持"), AnswerCitation("EVIDENCE:invented", "不存在")))),
            counterEvidence = emptyList(),
            uncertainty = "",
        )
        val selected = listOf(LayeredSemanticHit("EVIDENCE", "1", "原始证据", "书", "章", "FACT", "CONFIRMED", .9f))

        val record = ChatHistoryRecords.structuredFromRetrievedEvidence("assistant", answer, selected)

        assertEquals(listOf("EVIDENCE:1"), record.citations.map { it.citationId })
        assertTrue(record.links.any { it.citationId == "EVIDENCE:invented" })
    }
}
