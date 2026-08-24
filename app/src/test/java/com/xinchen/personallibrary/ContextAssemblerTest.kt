package com.xinchen.personallibrary

import com.xinchen.personallibrary.data.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContextAssemblerTest {
    @Test fun keepsRecentMessagesAndCompressesOlderHistory() {
        val messages = (1..30).map { ContextMessage(if (it % 2 == 0) "ASSISTANT" else "USER", "消息$it" + "内容".repeat(100)) }
        val result = ContextAssembler.assemble(emptyList(), messages)
        assertTrue(result.recentMessages.size < messages.size)
        assertTrue(result.historySummary.isNotBlank())
        assertTrue(result.estimatedChars <= 12_000)
    }

    @Test fun separatesProfileFromEvidence() {
        val evidence = LayeredSemanticHit("EVIDENCE", "1", "原文", "书", "章", "FACT", "CONFIRMED", .9f)
        val profile = LayeredSemanticHit("PROFILE", "2", "喜欢简洁回答", "", "", "PROFILE", "CONFIRMED", .8f)
        val result = ContextAssembler.assemble(listOf(evidence, profile), emptyList())
        assertEquals(listOf("1"), result.evidence.map { it.ownerId })
        assertEquals(listOf("2"), result.profiles.map { it.ownerId })
    }
}
