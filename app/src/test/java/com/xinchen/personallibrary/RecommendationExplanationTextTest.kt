package com.xinchen.personallibrary

import com.xinchen.personallibrary.data.RecommendationExplanationText
import com.xinchen.personallibrary.data.RecommendationExplanationIntegrity
import com.xinchen.personallibrary.data.RecommendationCard
import com.xinchen.personallibrary.infrastructure.local.BookEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class RecommendationExplanationTextTest {
    @Test
    fun removesInternalLayersAndNewlines() {
        val result = RecommendationExplanationText.normalize("FACT：最近关注关系。\n观点层：想理解边界。\nINFERENCE: 可从练习开始。")
        assertEquals("最近关注关系。 想理解边界。 可从练习开始。", result)
        assertFalse(result.contains('\n'))
    }

    @Test
    fun fragmentRemovesTrailingChinesePunctuationBeforeComposition() {
        assertEquals("正在把理解转化为行动", RecommendationExplanationText.fragment("正在把理解转化为行动。"))
        assertEquals("通过练习理解边界", RecommendationExplanationText.fragment("通过练习理解边界。，"))
    }

    @Test
    fun modelExplanationCannotChangeTrustedReadingFitOrScore() {
        val original = RecommendationCard("rec:1", BookEntity("book:1", "weread_candidate", "未读书", readingState = "UNREAD"), "EXPLORE", .72f, "本地说明", listOf("边界"), "")
        val merged = RecommendationExplanationIntegrity.merge(original, "模型生成的一段解释", listOf("关系"), "证据有限")
        assertEquals("EXPLORE", merged.fitType)
        assertEquals(.72f, merged.score)
        assertEquals("模型生成的一段解释", merged.reasonNow)
    }
}
