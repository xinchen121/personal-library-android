package com.xinchen.personallibrary.data

import com.xinchen.personallibrary.infrastructure.local.BookEntity
import com.xinchen.personallibrary.infrastructure.local.ConversationEntity
import com.xinchen.personallibrary.infrastructure.local.ConversationMessageEntity
import com.xinchen.personallibrary.infrastructure.local.ConversationSummaryEntity
import com.xinchen.personallibrary.infrastructure.local.MessageCitationEntity
import com.xinchen.personallibrary.infrastructure.local.MessageCitationView
import com.xinchen.personallibrary.infrastructure.local.MessageAnswerSectionEntity
import com.xinchen.personallibrary.infrastructure.local.AnswerSectionCitationEntity
import com.xinchen.personallibrary.infrastructure.local.HighlightEntity
import com.xinchen.personallibrary.infrastructure.local.LibraryDao
import com.xinchen.personallibrary.infrastructure.local.ReflectionEntity
import com.xinchen.personallibrary.infrastructure.local.SyncStateEntity
import com.xinchen.personallibrary.infrastructure.local.ThoughtEntity
import com.xinchen.personallibrary.infrastructure.weread.WeReadGateway
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import org.json.JSONArray
import org.json.JSONObject

data class SyncResult(val bookCount: Int, val highlightCount: Int, val reflectionCount: Int)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class LibraryRepository(private val dao: LibraryDao, private val gateway: WeReadGateway) {
    private val analysisIndexer = LocalAnalysisIndexer(dao)
    val books: Flow<List<BookEntity>> = dao.observeBooks()
    val thoughts: Flow<List<ThoughtEntity>> = dao.observeThoughts()
    val activityTimestamps: Flow<List<Long>> = dao.observeActivityTimestamps()
    val analysisChunkCount: Flow<Int> = dao.observeEvidenceChunkCount()
    data class ConversationItem(val message: ConversationMessageEntity, val citations: List<MessageCitationView>, val sections: List<MessageAnswerSectionEntity>, val sectionCitations: List<AnswerSectionCitationEntity>)
    private val activeConversationId = MutableStateFlow("main")
    val mainConversation: Flow<List<ConversationItem>> = activeConversationId.flatMapLatest { conversationId ->
        combine(dao.observeConversationMessages(conversationId), dao.observeMessageCitations(conversationId), dao.observeAnswerSections(conversationId), dao.observeAnswerSectionCitations(conversationId)) { messages, citations, sections, links ->
            val byMessage = citations.groupBy(MessageCitationView::messageId)
            val sectionsByMessage = sections.groupBy(MessageAnswerSectionEntity::messageId)
            val linksByMessage = links.groupBy(AnswerSectionCitationEntity::messageId)
            messages.map { ConversationItem(it, byMessage[it.id].orEmpty(), sectionsByMessage[it.id].orEmpty(), linksByMessage[it.id].orEmpty()) }
        }
    }

    fun currentConversationId(): String = activeConversationId.value
    suspend fun restoreConversation() {
        dao.getSyncState("active_conversation_id")?.takeIf(String::isNotBlank)?.let { activeConversationId.value = it }
    }
    suspend fun endConversation(): ConversationSummaryEntity? {
        val id = activeConversationId.value
        val messages = dao.getConversationMessages(id)
        if (messages.isEmpty()) return null
        val userMessages = messages.filter { it.role == "USER" }
        val assistantMessages = messages.filter { it.role == "ASSISTANT" }
        val title = userMessages.firstOrNull()?.content?.take(30).orEmpty().ifBlank { "AI 对话" }
        val keyPoints = userMessages.takeLast(4).joinToString("\n") { "用户询问：${it.content.take(160)}" }
        val summary = buildString {
            append("本轮围绕“").append(title).append("”展开，共 ").append(messages.size).append(" 条消息。")
            assistantMessages.lastOrNull()?.content?.takeIf(String::isNotBlank)?.let { append(" 最近结论：").append(it.take(500)) }
        }
        val item = ConversationSummaryEntity(id, title, summary, keyPoints, "", messages.size)
        dao.upsertConversationSummary(item)
        val nextId = java.util.UUID.randomUUID().toString()
        dao.putSyncState(SyncStateEntity("active_conversation_id", nextId))
        activeConversationId.value = nextId
        rebuildAnalysisIndex()
        return item
    }

    suspend fun addLocalBook(uri: String, title: String) = dao.upsertBooks(listOf(BookEntity("local:$uri", "local", title, localUri = uri)))
    suspend fun addThought(content: String, source: String, mood: String) { dao.insertThought(ThoughtEntity(content = content, source = source, mood = mood)); analysisIndexer.rebuild() }
    suspend fun saveConversationMessage(conversationId: String, messageId: String, role: String, content: String, createdAt: Long = System.currentTimeMillis()) {
        val existing = dao.getConversation(conversationId)
        dao.upsertConversation(ConversationEntity(conversationId, existing?.title ?: content.take(30).ifBlank { "AI对话" }, existing?.createdAt ?: createdAt, createdAt))
        dao.upsertConversationMessage(ConversationMessageEntity(messageId, conversationId, role, content, createdAt))
        analysisIndexer.rebuild()
    }
    suspend fun saveUserMessage(userMessageId: String, userContent: String, createdAt: Long = System.currentTimeMillis()) {
        val conversationId = currentConversationId()
        val existing = dao.getConversation(conversationId)
        dao.upsertConversation(ConversationEntity(conversationId, existing?.title ?: userContent.take(30), existing?.createdAt ?: createdAt, createdAt))
        dao.upsertConversationMessage(ConversationMessageEntity(userMessageId, conversationId, "USER", userContent, createdAt))
        analysisIndexer.rebuild()
    }
    suspend fun saveConversationExchange(conversationId: String, userMessageId: String, userContent: String, assistantMessageId: String, assistantContent: String, citations: List<MessageCitationEntity> = emptyList(), sections: List<MessageAnswerSectionEntity> = emptyList(), sectionCitations: List<AnswerSectionCitationEntity> = emptyList(), createdAt: Long = System.currentTimeMillis()) {
        val existing = dao.getConversation(conversationId)
        dao.saveConversationExchange(
            ConversationEntity(conversationId, existing?.title ?: userContent.take(30), existing?.createdAt ?: createdAt, createdAt),
            ConversationMessageEntity(userMessageId, conversationId, "USER", userContent, createdAt),
            ConversationMessageEntity(assistantMessageId, conversationId, "ASSISTANT", assistantContent, createdAt + 1),
            citations,
            sections,
            sectionCitations,
        )
        analysisIndexer.rebuild()
    }
    suspend fun getHighlights(bookId: String): List<HighlightEntity> = dao.getHighlights(bookId)
    suspend fun getReflections(bookId: String): List<ReflectionEntity> = dao.getReflections(bookId)
    suspend fun rebuildAnalysisIndex(): Int = analysisIndexer.rebuild().also {
        dao.putSyncState(SyncStateEntity("active_chunk_version", LocalAnalysisIndexer.CHUNK_VERSION))
    }
    suspend fun ensureAnalysisIndex(): Int = if (dao.getEvidenceChunkCount() == 0 || dao.getSyncState("active_chunk_version") != LocalAnalysisIndexer.CHUNK_VERSION) {
        rebuildAnalysisIndex()
    } else dao.getEvidenceChunkCount()
    suspend fun searchAnalysis(query: String) = dao.searchAnalysisChunks(query.trim())
    suspend fun searchTools(query: String) = dao.searchToolKnowledge(query.trim())

    suspend fun testWeReadConnection(apiKey: String) {
        call(apiKey, "/user/notebooks", mapOf("count" to 1))
    }

    suspend fun syncWeRead(apiKey: String): SyncResult {
        val now = System.currentTimeMillis()
        val shelf = syncShelfAndCandidates(apiKey, now)
        val notebookItems = fetchNotebookItems(apiKey)
        val counts = notebookItems.mapNotNull { syncNotebookItem(apiKey, it, now) }
        dao.putSyncState(SyncStateEntity("weread_last_success", now.toString()))
        rebuildAnalysisIndex()
        return SyncResult(shelf.visibleItemCount, counts.sumOf { it.first }, counts.sumOf { it.second })
    }

    private suspend fun syncShelfAndCandidates(apiKey: String, now: Long): WeReadShelfCatalog {
        val shelf = WeReadCatalogParser.parseShelf(call(apiKey, "/shelf/sync", emptyMap()), now)
        if (shelf.books.isNotEmpty()) dao.upsertBooks(shelf.books)
        val discovery = call(apiKey, "/book/recommend", mapOf("count" to 30, "maxIdx" to 0))
        dao.replaceRecommendationCandidates(
            WeReadCatalogParser.parseRecommendationCandidates(
                discovery,
                shelf.books.mapTo(hashSetOf()) { it.id },
                now,
            ),
        )
        dao.putSyncState(SyncStateEntity("weread_shelf_electronic_count", shelf.electronicBookCount.toString()))
        dao.putSyncState(SyncStateEntity("weread_shelf_album_count", shelf.albumCount.toString()))
        dao.putSyncState(SyncStateEntity("weread_shelf_has_articles", shelf.hasArticleCollection.toString()))
        return shelf
    }

    private suspend fun fetchNotebookItems(apiKey: String): List<JSONObject> {
        val notebookItems = mutableListOf<JSONObject>()
        var lastSort: Long? = null
        do {
            val fields = mutableMapOf<String, Any?>("count" to 20).apply { lastSort?.let { put("lastSort", it) } }
            val page = call(apiKey, "/user/notebooks", fields)
            val books = page.optJSONArray("books") ?: JSONArray()
            for (index in 0 until books.length()) notebookItems += books.getJSONObject(index)
            val hasMore = page.optInt("hasMore") == 1
            lastSort = if (hasMore && books.length() > 0) books.getJSONObject(books.length() - 1).optLong("sort") else null
        } while (hasMore && lastSort != null)
        return notebookItems
    }

    private suspend fun syncNotebookItem(apiKey: String, item: JSONObject, now: Long): Pair<Int, Int>? {
        val bookInfo = item.optJSONObject("book") ?: JSONObject()
        val bookId = item.optString("bookId").ifBlank { bookInfo.optString("bookId") }
        if (bookId.isBlank()) return null
        val highlights = parseHighlights(bookId, call(apiKey, "/book/bookmarklist", mapOf("bookId" to bookId)))
        val reflections = fetchReflections(apiKey, bookId)
        val rawProgress = item.optDouble("readingProgress", 0.0).toFloat()
        val progress = if (rawProgress > 1f) rawProgress / 100f else rawProgress
        val existing = dao.getBook("weread:$bookId")
        val readingState = when {
            existing?.readingState == "FINISHED" || progress >= .95f -> "FINISHED"
            progress > 0f || highlights.isNotEmpty() || reflections.isNotEmpty() -> "STARTED"
            else -> existing?.readingState ?: "UNREAD"
        }
        val book = BookEntity(
            id = "weread:$bookId", source = "weread", title = bookInfo.optString("title", "未命名书籍"),
            author = bookInfo.optString("author").ifBlank { existing?.author.orEmpty() },
            coverUrl = bookInfo.optString("cover").ifBlank { existing?.coverUrl }, readingProgress = progress,
            highlightCount = item.optInt("noteCount"), reflectionCount = item.optInt("reviewCount"), bookmarkCount = item.optInt("bookmarkCount"),
            intro = existing?.intro.orEmpty(), category = existing?.category.orEmpty(), deepLink = existing?.deepLink,
            readingState = readingState, readUpdateTime = existing?.readUpdateTime ?: 0, updatedAt = existing?.updatedAt ?: now,
        )
        dao.saveWeReadBook(book, highlights, reflections)
        return highlights.size to reflections.size
    }

    private suspend fun fetchReflections(apiKey: String, bookId: String): List<ReflectionEntity> {
        val result = mutableListOf<ReflectionEntity>(); var syncKey = 0L
        do {
            val page = call(apiKey, "/review/list/mine", mapOf("bookid" to bookId, "count" to 20, "synckey" to syncKey))
            val reviews = page.optJSONArray("reviews") ?: JSONArray()
            for (index in 0 until reviews.length()) {
                val wrapper = reviews.getJSONObject(index); val review = wrapper.optJSONObject("review") ?: wrapper
                val id = review.optString("reviewId").ifBlank { wrapper.optString("reviewId") }
                if (id.isNotBlank()) result += ReflectionEntity(id, "weread:$bookId", review.optLongOrNull("chapterUid"), review.optString("chapterName"), review.optString("content"), review.optString("abstract").ifBlank { null }, review.optString("range").ifBlank { null }, review.optLong("createTime"))
            }
            val hasMore = page.optInt("hasMore") == 1
            syncKey = page.optLong("synckey")
        } while (hasMore && syncKey > 0)
        return result
    }

    private fun parseHighlights(bookId: String, response: JSONObject): List<HighlightEntity> {
        val chapters = mutableMapOf<Long, String>(); val chapterArray = response.optJSONArray("chapters") ?: JSONArray()
        for (index in 0 until chapterArray.length()) chapterArray.getJSONObject(index).let { chapters[it.optLong("chapterUid")] = it.optString("title") }
        val updated = response.optJSONArray("updated") ?: JSONArray()
        return buildList {
            for (index in 0 until updated.length()) updated.getJSONObject(index).let { item ->
                val id = item.optString("bookmarkId"); val chapterUid = item.optLongOrNull("chapterUid")
                if (id.isNotBlank()) add(HighlightEntity(id, "weread:$bookId", chapterUid, chapters[chapterUid] ?: "", item.optString("markText"), item.optString("range").ifBlank { null }, item.optInt("colorStyle"), item.optLong("createTime")))
            }
        }
    }

    private suspend fun call(apiKey: String, apiName: String, fields: Map<String, Any?>): JSONObject {
        val json = JSONObject(gateway.call("Bearer $apiKey", WeReadGateway.body(apiName, fields)).string())
        json.optJSONObject("upgrade_info")?.let { error(it.optString("message", "微信读书 Skill 需要升级")) }
        if (json.optInt("errcode", 0) != 0) error(json.optString("errmsg", "微信读书接口返回错误 ${json.optInt("errcode")}"))
        return json
    }
}

private fun JSONObject.optLongOrNull(name: String): Long? = if (has(name) && !isNull(name)) optLong(name) else null
