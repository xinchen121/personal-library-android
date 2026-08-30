package com.xinchen.personallibrary.data

import com.xinchen.personallibrary.infrastructure.local.BookEntity
import com.xinchen.personallibrary.infrastructure.local.RecommendationCandidateEntity
import org.json.JSONArray
import org.json.JSONObject

internal data class WeReadShelfCatalog(
    val books: List<BookEntity>,
    val electronicBookCount: Int,
    val albumCount: Int,
    val hasArticleCollection: Boolean,
) {
    val visibleItemCount: Int get() = electronicBookCount + albumCount + if (hasArticleCollection) 1 else 0
}

internal object WeReadCatalogParser {
    fun parseShelf(response: JSONObject, now: Long = System.currentTimeMillis()): WeReadShelfCatalog {
        val electronic = response.optJSONArray("books") ?: JSONArray()
        val albums = response.optJSONArray("albums") ?: JSONArray()
        val books = buildList {
            for (index in 0 until electronic.length()) {
                val item = electronic.optJSONObject(index) ?: continue
                val bookId = item.optString("bookId")
                if (bookId.isBlank()) continue
                val readUpdateTime = epochMillis(item.optLong("readUpdateTime"))
                val finished = item.optInt("finishReading") == 1
                add(
                    BookEntity(
                        id = "weread:$bookId",
                        source = "weread",
                        title = item.optString("title", "未命名书籍"),
                        author = item.optString("author"),
                        coverUrl = item.optString("cover").ifBlank { null },
                        readingProgress = if (finished) 1f else 0f,
                        intro = item.optString("intro"),
                        category = item.optString("category"),
                        deepLink = item.optString("deepLink").ifBlank { null },
                        readingState = when {
                            finished -> "FINISHED"
                            readUpdateTime > 0 -> "STARTED"
                            else -> "UNREAD"
                        },
                        readUpdateTime = readUpdateTime,
                        updatedAt = epochMillis(item.optLong("updateTime")).takeIf { it > 0 } ?: now,
                    ),
                )
            }
            for (index in 0 until albums.length()) {
                val wrapper = albums.optJSONObject(index) ?: continue
                val info = wrapper.optJSONObject("albumInfo") ?: JSONObject()
                val extra = wrapper.optJSONObject("albumInfoExtra") ?: JSONObject()
                val albumId = info.optString("albumId")
                if (albumId.isBlank()) continue
                val readUpdateTime = epochMillis(extra.optLong("lectureReadUpdateTime"))
                add(
                    BookEntity(
                        id = "weread-album:$albumId",
                        source = "weread_album",
                        title = info.optString("name", "未命名有声书"),
                        author = info.optString("authorName"),
                        coverUrl = info.optString("cover").ifBlank { null },
                        intro = info.optString("intro"),
                        category = "有声书",
                        readingState = if (readUpdateTime > 0) "STARTED" else "UNREAD",
                        readUpdateTime = readUpdateTime,
                        updatedAt = epochMillis(info.optLong("updateTime")).takeIf { it > 0 } ?: now,
                    ),
                )
            }
        }
        val mp = response.optJSONObject("mp")
        return WeReadShelfCatalog(
            books = books,
            electronicBookCount = electronic.length(),
            albumCount = albums.length(),
            hasArticleCollection = mp != null && mp.length() > 0,
        )
    }

    fun parseRecommendationCandidates(
        response: JSONObject,
        excludedBookIds: Set<String>,
        now: Long = System.currentTimeMillis(),
    ): List<RecommendationCandidateEntity> {
        val books = response.optJSONArray("books") ?: JSONArray()
        return buildList {
            for (index in 0 until books.length()) {
                val item = books.optJSONObject(index) ?: continue
                val bookId = item.optString("bookId")
                val id = "weread:$bookId"
                if (bookId.isBlank() || id in excludedBookIds || item.optInt("type", 0) != 0) continue
                add(
                    RecommendationCandidateEntity(
                        id = id,
                        title = item.optString("title", "未命名书籍"),
                        author = item.optString("author"),
                        coverUrl = item.optString("cover").ifBlank { null },
                        intro = item.optString("intro"),
                        category = item.optString("category"),
                        deepLink = item.optString("deepLink").ifBlank { null },
                        discoveryReason = item.optString("reason"),
                        updatedAt = now - index,
                    ),
                )
            }
        }.distinctBy(RecommendationCandidateEntity::id)
    }

    private fun epochMillis(value: Long): Long = when {
        value <= 0 -> 0
        value < 10_000_000_000L -> value * 1_000
        else -> value
    }
}
