package com.xinchen.personallibrary

import com.xinchen.personallibrary.data.LayeredSemanticHit
import com.xinchen.personallibrary.data.RetrievalPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RetrievalPolicyTest {
    private fun hit(id: String, content: String, score: Float, layer: String = "OPINION", book: String = "") =
        LayeredSemanticHit("EVIDENCE", id, content, book, "", layer, "CONFIRMED", score)

    @Test fun filtersWeakAndNearDuplicateResults() {
        val results = RetrievalPolicy.candidates(listOf(
            hit("1", "我希望持续学习并建立长期目标", .72f),
            hit("2", "我希望持续学习，建立长期目标。", .71f),
            hit("3", "球性的蔬菜也很棒", .31f),
        ))
        assertEquals(listOf("1"), results.map { it.ownerId })
    }

    @Test fun limitsOneBookAndBalancesLayers() {
        val sameBookContents = listOf("睡眠能够帮助巩固记忆", "刻意练习需要及时反馈", "复利来自长期积累", "情绪命名有助于调节", "关系需要清晰边界")
        val sameBook = sameBookContents.mapIndexed { index, content -> hit("b$index", content, .8f - index / 100f, "FACT", "书A") }
        val opinionContents = listOf("我想建立稳定作息", "我更珍惜独处时间", "我准备学习摄影", "我希望改善沟通", "我倾向长期主义", "我正在记录饮食", "我愿意接受反馈", "我需要减少拖延", "我想培养耐心", "我重视诚实表达")
        val opinions = opinionContents.mapIndexed { index, content -> hit("o$index", content, .75f - index / 100f) }
        val results = RetrievalPolicy.candidates(sameBook + opinions)
        assertEquals(3, results.count { it.bookTitle == "书A" })
        assertEquals(8, results.count { it.layer == "OPINION" })
        assertTrue(RetrievalPolicy.fallbackSelection(results).size <= RetrievalPolicy.RERANK_LIMIT)
    }

    @Test fun keepsToolKnowledgeInItsOwnLayerBudget() {
        val contents = listOf("查询本地书架", "生成思想时间轴", "打开引用原文", "切换人工智能模型", "同步微信读书", "更新长期用户画像", "整理最近聊天消息", "解析文档章节结构")
        val tools = contents.mapIndexed { index, content ->
            LayeredSemanticHit("EVIDENCE", "tool-$index", content, "", "", "TOOL", "CONFIRMED", .9f - index / 100f)
        }
        assertEquals(4, RetrievalPolicy.candidates(tools).size)
    }
}
