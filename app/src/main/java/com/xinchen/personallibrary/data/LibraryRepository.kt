package com.xinchen.personallibrary.data

import com.xinchen.personallibrary.data.local.BookEntity
import com.xinchen.personallibrary.data.local.HighlightEntity
import com.xinchen.personallibrary.data.local.LibraryDao
import com.xinchen.personallibrary.data.local.ReflectionEntity
import com.xinchen.personallibrary.data.local.SyncStateEntity
import com.xinchen.personallibrary.data.local.ThoughtEntity
import com.xinchen.personallibrary.data.remote.WeReadGateway
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

data class SyncResult(val bookCount: Int, val highlightCount: Int, val reflectionCount: Int)

class LibraryRepository(private val dao: LibraryDao, private val gateway: WeReadGateway) {
    private val analysisIndexer = LocalAnalysisIndexer(dao)
    val books: Flow<List<BookEntity>> = dao.observeBooks()
    val thoughts: Flow<List<ThoughtEntity>> = dao.observeThoughts()
    val analysisChunkCount: Flow<Int> = dao.observeAnalysisChunkCount()

    suspend fun addLocalBook(uri: String, title: String) = dao.upsertBooks(listOf(BookEntity("local:$uri", "local", title, localUri = uri)))
    suspend fun addThought(content: String, source: String, mood: String) { dao.insertThought(ThoughtEntity(content = content, source = source, mood = mood)); analysisIndexer.rebuild() }
    suspend fun getHighlights(bookId: String): List<HighlightEntity> = dao.getHighlights(bookId)
    suspend fun getReflections(bookId: String): List<ReflectionEntity> = dao.getReflections(bookId)
    suspend fun rebuildAnalysisIndex(): Int = analysisIndexer.rebuild()
    suspend fun ensureAnalysisIndex(): Int = if (dao.getAnalysisChunkCount() == 0) analysisIndexer.rebuild() else dao.getAnalysisChunkCount()
    suspend fun searchAnalysis(query: String) = dao.searchAnalysisChunks(query.trim())

    suspend fun testWeReadConnection(apiKey: String) {
        call(apiKey, "/user/notebooks", mapOf("count" to 1))
    }

    suspend fun syncWeRead(apiKey: String): SyncResult {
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

        var highlightTotal = 0
        var reflectionTotal = 0
        notebookItems.forEach { item ->
            val bookInfo = item.optJSONObject("book") ?: JSONObject()
            val bookId = item.optString("bookId").ifBlank { bookInfo.optString("bookId") }
            if (bookId.isBlank()) return@forEach
            val highlightResponse = call(apiKey, "/book/bookmarklist", mapOf("bookId" to bookId))
            val highlights = parseHighlights(bookId, highlightResponse)
            val reflections = fetchReflections(apiKey, bookId)
            val rawProgress = item.optDouble("readingProgress", 0.0).toFloat()
            val book = BookEntity(
                id = "weread:$bookId", source = "weread", title = bookInfo.optString("title", "未命名书籍"),
                author = bookInfo.optString("author"), coverUrl = bookInfo.optString("cover").ifBlank { null },
                readingProgress = if (rawProgress > 1f) rawProgress / 100f else rawProgress,
                highlightCount = item.optInt("noteCount"), reflectionCount = item.optInt("reviewCount"),
                bookmarkCount = item.optInt("bookmarkCount"), updatedAt = System.currentTimeMillis(),
            )
            dao.saveWeReadBook(book, highlights, reflections)
            highlightTotal += highlights.size; reflectionTotal += reflections.size
        }
        dao.putSyncState(SyncStateEntity("weread_last_success", System.currentTimeMillis().toString()))
        analysisIndexer.rebuild()
        return SyncResult(notebookItems.size, highlightTotal, reflectionTotal)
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
