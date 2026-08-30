package com.xinchen.personallibrary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileStatementParagraphsTest {
    @Test fun shortStatementStaysWhole() {
        val result = com.xinchen.personallibrary.ui.profileStatementParagraphs("用户善于反思。", "新晨")
        assertEquals(listOf("新晨善于反思。"), result)
    }

    @Test fun longStatementSplitsIntoAtMostFiveParagraphsAndKeepsPeriods() {
        val statement = (1..12).joinToString("。") { "这是第${it}句话" } + "。"
        val result = com.xinchen.personallibrary.ui.profileStatementParagraphs(statement, "新晨")
        assertTrue(result.size in 3..5)
        assertTrue(result.all { it.endsWith("。") })
        assertTrue(result.joinToString("").contains("这是第12句话。"))
    }

    @Test fun genericUserWordIsReplacedWithDisplayName() {
        val result = com.xinchen.personallibrary.ui.profileStatementParagraphs("该用户是思考者。用户重视实践。", "新晨")
        assertTrue(result.all { !it.contains("该用户") && !it.contains("用户") })
        assertTrue(result.first().startsWith("新晨"))
    }
}
