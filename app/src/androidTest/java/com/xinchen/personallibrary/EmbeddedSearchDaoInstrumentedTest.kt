package com.xinchen.personallibrary

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.xinchen.personallibrary.data.LibraryRepository
import com.xinchen.personallibrary.infrastructure.local.AppDatabase
import com.xinchen.personallibrary.infrastructure.local.EvidenceChunkEntity
import com.xinchen.personallibrary.infrastructure.local.EmbeddingRecordEntity
import com.xinchen.personallibrary.infrastructure.weread.WeReadGateway
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.RequestBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EmbeddedSearchDaoInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = database.close()

    @Test
    fun embeddedSearchKeepsToolDocEvidenceWithoutBookId() = runBlocking {
        val dao = database.libraryDao()
        val toolDocId = dao.upsertEvidenceChunk(
            EvidenceChunkEntity(
                sourceType = "tool_doc",
                sourceId = "tool:count_keyword_occurrences",
                bookId = null,
                bookTitle = "",
                chapterTitle = "",
                content = "统计关键词在本地笔记中的出现次数。",
                normalizedContent = "统计关键词在本地笔记中的出现次数",
                contentHash = "tool-doc-hash",
                chunkVersion = "v1",
                createdAt = 1_760_000_000_000,
            ),
        )
        val highlightId = dao.upsertEvidenceChunk(
            EvidenceChunkEntity(
                sourceType = "highlight",
                sourceId = "highlight:1",
                bookId = "book-1",
                bookTitle = "亲密关系",
                chapterTitle = "社会交换",
                content = "人们离开关系并非因为不幸福，而是因为看到了更好的前景。",
                normalizedContent = "人们离开关系并非因为不幸福而是因为看到了更好的前景",
                contentHash = "highlight-hash",
                chunkVersion = "v1",
                createdAt = 1_760_000_000_000,
            ),
        )
        dao.upsertEmbedding(EmbeddingRecordEntity(ownerType = "EVIDENCE", ownerId = toolDocId.toString(), modelName = "test-model", dimension = 4, contentHash = "tool-doc-hash", vector = byteArrayOf(1, 2, 3, 4)))
        dao.upsertEmbedding(EmbeddingRecordEntity(ownerType = "EVIDENCE", ownerId = highlightId.toString(), modelName = "test-model", dimension = 4, contentHash = "highlight-hash", vector = byteArrayOf(5, 6, 7, 8)))

        val items = dao.getEmbeddedSearchItems("test-model")

        assertEquals(2, items.size)
        val toolDoc = items.single { it.ownerId == toolDocId.toString() }
        assertEquals("", toolDoc.bookId)
        assertEquals("TOOL", toolDoc.layer)
        val highlight = items.single { it.ownerId == highlightId.toString() }
        assertEquals("book-1", highlight.bookId)
        assertEquals("EVIDENCE", highlight.layer)
    }

    @Test
    fun saveUserMessageKeepsQuestionWhenNoAssistantReplyFollows() = runBlocking {
        val repository = LibraryRepository(database.libraryDao(), object : WeReadGateway {
            override suspend fun call(authorization: String, body: RequestBody): okhttp3.ResponseBody = throw UnsupportedOperationException()
        })
        repository.saveUserMessage("user-1", "我在亲密关系里学到过什么？")

        val messages = database.libraryDao().observeConversationMessages(repository.currentConversationId()).first()
        assertEquals(1, messages.size)
        assertEquals("USER", messages.single().role)
        assertEquals("我在亲密关系里学到过什么？", messages.single().content)
        assertTrue(repository.currentConversationId().isNotBlank())
    }
}
