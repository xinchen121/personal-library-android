package com.xinchen.personallibrary

import com.xinchen.personallibrary.data.AgentPlanner
import com.xinchen.personallibrary.data.ToolExecutionResult
import com.xinchen.personallibrary.data.ToolResultKind
import com.xinchen.personallibrary.data.ToolResultValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentPlannerTest {
    @Test fun plansExactLibraryStatisticsBeforeRag() {
        val plan = AgentPlanner.plan("有多少本书的笔记")!!
        assertEquals("get_library_stats", plan.calls.single().toolId)
        assertFalse(plan.useModelAfterTools)
    }

    @Test fun plansNamedBookNotes() = assertEquals(
        "get_book_notes",
        AgentPlanner.plan("《悉达多》有哪些笔记")!!.calls.single().toolId,
    )

    @Test fun synthesisQuestionOnNamedBookFetchesNotesThenUsesModel() {
        val plan = AgentPlanner.plan("《霍乱时期的爱情》为什么？请结合我的想法和划线的来说明")!!
        assertEquals("get_book_notes", plan.calls.single().toolId)
        assertTrue("综合类问题必须把工具结果交给模型整理", plan.useModelAfterTools)
    }

    @Test fun bookInsightQuestionGroundsInPersonalNotes() {
        val plan = AgentPlanner.plan("从这本书里我可以得到的3个启示")!!
        assertEquals("get_book_notes", plan.calls.single().toolId)
        assertTrue(plan.useModelAfterTools)
    }

    @Test fun plainNoteLookupStaysDirectWithoutModel() {
        val plan = AgentPlanner.plan("《悉达多》有哪些笔记")!!
        assertEquals("get_book_notes", plan.calls.single().toolId)
        assertFalse(plan.useModelAfterTools)
    }

    @Test fun plansNamedBookCountAsBookStats() = assertEquals(
        "get_book_stats",
        AgentPlanner.plan("《悉达多》有多少条笔记")!!.calls.single().toolId,
    )

    @Test fun plansLongTermProfileRead() = assertEquals(
        "get_long_term_profile",
        AgentPlanner.plan("你怎么看我的长期画像")!!.calls.single().toolId,
    )

    @Test fun plansTimelineWriteBeforeTimelineRead() = assertEquals(
        "generate_timeline",
        AgentPlanner.plan("帮我重新生成时间轴")!!.calls.single().toolId,
    )

    @Test fun plansDarkLineReadAndRefreshThroughTimelineTools() {
        assertEquals("get_timeline", AgentPlanner.plan("我的五条暗线是什么")!!.calls.single().toolId)
        assertEquals("generate_timeline", AgentPlanner.plan("重新生成暗线")!!.calls.single().toolId)
    }

    @Test fun plansModelSwitch() = assertEquals(
        "switch_ai_model",
        AgentPlanner.plan("切换到 DeepSeek")!!.calls.single().toolId,
    )

    @Test fun extractsQuotedKeyword() = assertEquals(
        "主体性",
        AgentPlanner.plan("帮我找出提到“主体性”的内容")!!.calls.single().arguments["query"],
    )

    @Test fun leavesSynthesisQuestionForRagAndModel() = assertNull(
        AgentPlanner.plan("为什么我最近的关注主题发生了变化"),
    )

    @Test fun contentQuestionDoesNotBecomePlainBookList() = assertEquals(
        "keyword_search",
        AgentPlanner.plan("哪些书提到自由")!!.calls.single().toolId,
    )

    @Test fun occurrenceCountDoesNotBecomeLibraryStats() = assertEquals(
        "count_keyword_occurrences",
        AgentPlanner.plan("书里的“自由”出现多少次")!!.calls.single().toolId,
    )

    @Test fun generalKnowledgeStillFallsThroughToModelPath() = assertNull(
        AgentPlanner.plan("牛顿第二定律是什么"),
    )

    @Test fun currentBookStatisticsUseTheSingleBookTool() = assertEquals(
        "get_book_stats",
        AgentPlanner.plan("这本书有多少条划线")!!.calls.single().toolId,
    )

    @Test fun currentBookComparisonUsesTheComparisonTool() = assertEquals(
        "compare_books",
        AgentPlanner.plan("这本书和《自由论》有什么冲突")!!.calls.single().toolId,
    )

    @Test fun recommendationActionWinsOverBookQuantityCue() {
        val plan = AgentPlanner.plan("你现在给我推荐几本书")!!
        assertEquals("recommend_books", plan.calls.single().toolId)
        assertFalse(plan.useModelAfterTools)
    }

    @Test fun explicitRefreshUsesTheWriteRecommendationTool() = assertEquals(
        "refresh_recommendations",
        AgentPlanner.plan("给我换一批推荐")!!.calls.single().toolId,
    )

    @Test fun currentBookIntroductionUsesGroundedModelSynthesis() {
        val plan = AgentPlanner.plan("@《长安的荔枝》 请详细介绍一下这本书")!!
        assertEquals("introduce_book", plan.calls.single().toolId)
        assertTrue(plan.useModelAfterTools)
    }

    @Test fun plainLibraryCountStillUsesStatisticsTool() = assertEquals(
        "get_library_stats",
        AgentPlanner.plan("我的书架一共有几本书")!!.calls.single().toolId,
    )

    @Test fun resultContractRejectsStatisticsReturnedForRecommendation() {
        val plan = AgentPlanner.plan("推荐几本书")!!
        val validation = ToolResultValidator.validate(
            plan,
            listOf(ToolExecutionResult("recommend_books", "共有 116 本书", resultKind = ToolResultKind.LIBRARY_STATS)),
        )
        assertFalse(validation.isValid)
    }

    @Test fun extractKeywordStripsQuotesAndMeasurePhrases() {
        assertEquals("关系", AgentPlanner.extractKeyword("\"关系\"这个词"))
        assertEquals("孤独", AgentPlanner.extractKeyword("找出所有提到“孤独”的内容"))
        assertTrue(AgentPlanner.extractKeyword("统计“自由”出现的次数").contains("自由"))
    }
}
