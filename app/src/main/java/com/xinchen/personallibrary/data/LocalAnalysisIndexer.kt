package com.xinchen.personallibrary.data

import com.xinchen.personallibrary.data.local.AnalysisChunkEntity
import com.xinchen.personallibrary.data.local.LibraryDao

class LocalAnalysisIndexer(private val dao: LibraryDao) {
    suspend fun rebuild(): Int {
        val books = dao.getAllBooks().associateBy { it.id }
        val chunks = buildList {
            dao.getAllHighlights().forEach { item ->
                split(item.text).forEachIndexed { index, text ->
                    add(AnalysisChunkEntity(sourceType = "highlight", sourceId = "${item.id}:$index", bookId = item.bookId, bookTitle = books[item.bookId]?.title.orEmpty(), chapterTitle = item.chapterTitle, content = text, normalizedContent = normalize(text), createdAt = item.createdAt))
                }
            }
            dao.getAllReflections().forEach { item ->
                val combined = listOfNotNull(item.highlightText?.takeIf(String::isNotBlank)?.let { "原文：$it" }, item.content.takeIf(String::isNotBlank)?.let { "我的想法：$it" }).joinToString("\n")
                split(combined).forEachIndexed { index, text ->
                    add(AnalysisChunkEntity(sourceType = "reflection", sourceId = "${item.id}:$index", bookId = item.bookId, bookTitle = books[item.bookId]?.title.orEmpty(), chapterTitle = item.chapterTitle, content = text, normalizedContent = normalize(text), createdAt = item.createdAt))
                }
            }
            dao.getAllThoughts().forEach { item ->
                split(item.content).forEachIndexed { index, text ->
                    add(AnalysisChunkEntity(sourceType = "thought", sourceId = "${item.id}:$index", bookId = null, bookTitle = item.source, chapterTitle = item.mood, content = text, normalizedContent = normalize(text), createdAt = item.createdAt / 1000))
                }
            }
        }
        dao.replaceAnalysisChunks(chunks)
        return chunks.size
    }

    private fun normalize(value: String): String = value.replace(Regex("[\\s\\u00A0]+"), " ").trim()

    private fun split(value: String, maxLength: Int = 700): List<String> {
        val clean = normalize(value)
        if (clean.isBlank()) return emptyList()
        if (clean.length <= maxLength) return listOf(clean)
        val sentences = clean.split(Regex("(?<=[。！？；.!?;])"))
        val result = mutableListOf<String>(); var current = StringBuilder()
        sentences.forEach { sentence ->
            if (current.isNotEmpty() && current.length + sentence.length > maxLength) { result += current.toString().trim(); current = StringBuilder() }
            if (sentence.length > maxLength) sentence.chunked(maxLength).forEach { part -> if (current.isEmpty()) result += part else { result += current.toString().trim(); current = StringBuilder(); result += part } }
            else current.append(sentence)
        }
        if (current.isNotEmpty()) result += current.toString().trim()
        return result.filter(String::isNotBlank)
    }
}
