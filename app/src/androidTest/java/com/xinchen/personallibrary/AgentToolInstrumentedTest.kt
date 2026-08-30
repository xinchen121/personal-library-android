package com.xinchen.personallibrary

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.xinchen.personallibrary.data.AgentPlanner
import com.xinchen.personallibrary.data.LocalAnalysisIndexer
import com.xinchen.personallibrary.data.LocalToolExecutor
import com.xinchen.personallibrary.data.BookContextSearchRepository
import com.xinchen.personallibrary.data.LocalEmbeddingRepository
import com.xinchen.personallibrary.data.RecommendationRepository
import com.xinchen.personallibrary.infrastructure.local.AppDatabase
import com.xinchen.personallibrary.infrastructure.local.BookEntity
import com.xinchen.personallibrary.infrastructure.local.HighlightEntity
import com.xinchen.personallibrary.infrastructure.local.LibraryDao
import com.xinchen.personallibrary.infrastructure.local.ProfileClaimEntity
import com.xinchen.personallibrary.infrastructure.local.ReflectionEntity
import com.xinchen.personallibrary.infrastructure.local.RecommendationCandidateEntity
import com.xinchen.personallibrary.infrastructure.local.ThoughtEntity
import com.xinchen.personallibrary.infrastructure.local.TimelinePeriodEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AgentToolInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var database: AppDatabase
    private lateinit var dao: LibraryDao
    private lateinit var executor: LocalToolExecutor

    @Before
    fun setUp() = runBlocking {
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        dao = database.libraryDao()
        executor = LocalToolExecutor(dao)
        dao.upsertBooks(listOf(
            BookEntity("book:1", "weread", "亲密关系", "测试作者", readingProgress = .5f, highlightCount = 2, reflectionCount = 1),
            BookEntity("book:2", "weread", "自由论", "测试作者", readingProgress = 1f, highlightCount = 1),
        ))
        dao.upsertHighlights(listOf(
            HighlightEntity("h1", "book:1", 1, "承诺", "承诺是关系得以延续的重要部分。", null, 0, 1_700_000_000),
            HighlightEntity("h2", "book:1", 2, "理解", "关系需要理解、边界与责任。", null, 0, 1_700_000_001),
            HighlightEntity("h3", "book:2", 1, "自由", "自由也意味着承担责任。", null, 0, 1_700_000_002),
        ))
        dao.upsertReflections(listOf(ReflectionEntity("r1", "book:1", 1, "承诺", "我更重视关系中的真诚承诺。", null, null, 1_700_000_003)))
        dao.insertThought(ThoughtEntity(content = "我想更清楚地理解自由与责任。", source = "测试", mood = "思考"))
        LocalAnalysisIndexer(dao).rebuild()
        dao.upsertProfileClaim(ProfileClaimEntity("profile_narrative_v1", "用户近期关注关系、自由与责任。", "NARRATIVE", confidence = .8f, contentHash = "profile-v1"))
        dao.insertTimelinePeriods(listOf(TimelinePeriodEntity("period:1", 1_699_900_000, 1_700_100_000, "理解边界", "重新理解自由与责任", "近期从关系中的承诺转向边界与责任。", .8f, "关系|自由|责任")))
        Unit
    }

    @After
    fun tearDown() = database.close()

    @Test
    fun reactReadToolsUseRealLocalDataAndAvoidSelfMatch() = runBlocking {
        val books = dao.getAllBooks()
        val notedBook = books.firstOrNull { it.highlightCount + it.reflectionCount > 0 } ?: books.first()

        val statisticsQuestion = "有多少本书的笔记"
        val statisticsPlan = requireNotNull(AgentPlanner.plan(statisticsQuestion))
        assertEquals("get_library_stats", statisticsPlan.calls.single().toolId)
        val statistics = executor.execute(statisticsPlan.calls.single())
        assertTrue(statistics.content.contains("${books.size} 本书"))
        assertFalse("不能再把用户问题本身当成答案", statistics.content.trim() == statisticsQuestion)

        val bookStatsQuestion = "《${notedBook.title}》有多少条笔记"
        val bookStatsPlan = requireNotNull(AgentPlanner.plan(bookStatsQuestion))
        assertEquals("get_book_stats", bookStatsPlan.calls.single().toolId)
        val bookStats = executor.execute(bookStatsPlan.calls.single())
        assertTrue(bookStats.content.contains(notedBook.title))
        assertTrue(bookStats.content.contains("划线"))

        val bookNotesQuestion = "《${notedBook.title}》有哪些笔记"
        val notesPlan = requireNotNull(AgentPlanner.plan(bookNotesQuestion))
        assertEquals("get_book_notes", notesPlan.calls.single().toolId)
        val notes = executor.execute(notesPlan.calls.single())
        assertTrue(notes.content.contains(notedBook.title))
        assertTrue(notes.content.contains("划线"))

        val keyword = dao.getAllHighlights().firstOrNull()?.text?.trim()?.take(2).orEmpty()
        if (keyword.length == 2) {
            val keywordPlan = requireNotNull(AgentPlanner.plan("帮我找出提到“$keyword”的内容"))
            assertEquals("keyword_search", keywordPlan.calls.single().toolId)
            val keywordResult = executor.execute(keywordPlan.calls.single())
            assertTrue(keywordResult.content.contains(keyword))
        }
    }

    @Test
    fun routingBoundariesKeepSearchCountsAndSynthesisSeparate() {
        assertEquals("keyword_search", AgentPlanner.plan("哪些书提到自由")?.calls?.single()?.toolId)
        assertEquals("count_keyword_occurrences", AgentPlanner.plan("书里的“自由”出现多少次")?.calls?.single()?.toolId)
        assertEquals("get_long_term_profile", AgentPlanner.plan("我的长期画像是什么")?.calls?.single()?.toolId)
        assertNotNull(AgentPlanner.plan("我上次聊过什么"))
        assertTrue("解释型问题应进入 RAG/模型路径", AgentPlanner.plan("为什么我最近总在关注关系问题") == null)
        assertTrue("一般知识问题不应误触发个人工具", AgentPlanner.plan("牛顿第二定律是什么") == null)
    }

    @Test
    fun recommendationRelationAndComparisonToolsUseRealRoomData() = runBlocking {
        val recommendation = executor.execute(com.xinchen.personallibrary.data.ToolCall("recommend_books", mapOf("query" to "结合我最近状态推荐三本书")))
        assertTrue(recommendation.content.contains("推荐"))
        assertFalse(recommendation.content.contains("当前版本还不能执行"))

        val relations = executor.execute(com.xinchen.personallibrary.data.ToolCall("get_book_relations", mapOf("query" to "这本书有哪些关联", "currentBookId" to "book:1")))
        assertTrue(relations.content.contains("亲密关系"))
        assertTrue(relations.content.contains("自由论"))

        val comparison = executor.execute(com.xinchen.personallibrary.data.ToolCall("compare_books", mapOf("query" to "这本书和《自由论》有什么冲突", "currentBookId" to "book:1")))
        assertTrue(comparison.content.contains("《亲密关系》与《自由论》"))
        assertTrue(comparison.content.contains("不同可能性"))
        assertTrue(comparison.content.contains("证据位置："))
        assertTrue(comparison.content.contains("《自由论》 · 自由"))
        assertTrue(comparison.evidence.isNotEmpty())

        val implicitRelated = executor.execute(com.xinchen.personallibrary.data.ToolCall("compare_books", mapOf("query" to "这本书和关联书有什么不同", "currentBookId" to "book:1")))
        assertTrue(implicitRelated.content.contains("《亲密关系》与《自由论》"))
        assertTrue(implicitRelated.evidence.all { it.bookId in setOf("book:1", "book:2") })
    }

    @Test
    fun bookScopedRagIncludesPositionsAndExcludesUnrelatedBook() = runBlocking {
        dao.upsertBooks(listOf(BookEntity("book:3", "weread", "饮食指南", "测试作者")))
        dao.upsertHighlights(listOf(HighlightEntity("h4", "book:3", 1, "早餐", "早餐需要均衡营养。", null, 0, 1_700_000_004)))
        LocalAnalysisIndexer(dao).rebuild()

        val result = BookContextSearchRepository(dao, LocalEmbeddingRepository(dao)).search("", "", "这本书与《自由论》关于责任有什么不同", "book:1")

        assertTrue(result.content.contains("位置：《亲密关系》"))
        assertTrue(result.content.contains("位置：《自由论》"))
        assertFalse(result.content.contains("饮食指南"))
        assertTrue(result.evidence.all { it.bookId in setOf("book:1", "book:2") })
        assertTrue(result.evidence.all { it.chapterTitle.isNotBlank() })
    }

    @Test
    fun currentBookStatsResolveTrustedPageContext() = runBlocking {
        val result = executor.execute(com.xinchen.personallibrary.data.ToolCall("get_book_stats", mapOf("query" to "这本书有多少条划线", "currentBookId" to "book:1")))
        assertTrue(result.content.contains("《亲密关系》"))
        assertTrue(result.content.contains("2 条划线"))
    }

    @Test
    fun introductionResolvesAnUnreadRecommendationCandidateWithoutInventingUserEvidence() = runBlocking {
        dao.upsertRecommendationCandidates(listOf(
            RecommendationCandidateEntity(
                id = "candidate:1",
                title = "一生之敌",
                author = "测试作者",
                intro = "一本讨论行动阻力与长期改变的作品。",
                category = "成长",
            ),
        ))

        val result = executor.execute(com.xinchen.personallibrary.data.ToolCall(
            "introduce_book",
            mapOf("query" to "@《一生之敌》 介绍一下这本书", "currentBookId" to "candidate:1"),
        ))

        assertTrue(result.content.contains("《一生之敌》"))
        assertTrue(result.content.contains("行动阻力与长期改变"))
        assertTrue(result.content.contains("暂无可引用的用户想法"))
        assertTrue(result.evidence.isEmpty())
    }

    @Test
    fun recommendationEngineUsesRealRoomDataAndPersistsStableBatch() = runBlocking {
        val repository = RecommendationRepository(dao)
        val first = repository.refreshHome(force = true)
        assertTrue(first.isNotEmpty())
        assertEquals("book:1", first.first().book.id)
        assertTrue(first.first().reasonNow.isNotBlank())

        val stable = repository.refreshHome(force = false)
        assertEquals(first.map { it.id }, stable.map { it.id })
        assertNotNull(dao.getActiveRecommendationBatch("HOME"))

        val rejectedBook = first.first()
        val reranked = repository.recordFeedback(rejectedBook.id, rejectedBook.book.id, "NOT_INTERESTED")
        assertFalse(reranked.any { it.book.id == rejectedBook.book.id })
        assertEquals("NOT_INTERESTED", dao.getRecommendationFeedback(rejectedBook.book.id).first().action)
    }
}
