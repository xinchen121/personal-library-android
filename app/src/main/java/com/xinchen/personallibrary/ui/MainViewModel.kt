package com.xinchen.personallibrary.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.xinchen.personallibrary.data.LibraryRepository
import com.xinchen.personallibrary.data.local.AppDatabase
import com.xinchen.personallibrary.data.remote.WeReadGateway
import com.xinchen.personallibrary.data.security.ApiKeyStore
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class Thought(val id: Long, val content: String, val source: String, val mood: String, val date: String)
data class Book(val id: String, val title: String, val uri: String, val progress: Float = 0f, val author: String = "", val source: String = "local", val highlightCount: Int = 0, val reflectionCount: Int = 0)
data class Highlight(val id: String, val chapter: String, val text: String, val date: String)
data class Reflection(val id: String, val chapter: String, val content: String, val highlightText: String?, val date: String)
data class AnalysisHit(val sourceType: String, val bookTitle: String, val chapterTitle: String, val content: String)
data class MainUiState(
    val thoughts: List<Thought> = emptyList(), val books: List<Book> = emptyList(), val selectedBook: Book? = null,
    val highlights: List<Highlight> = emptyList(), val reflections: List<Reflection> = emptyList(), val isLoadingBook: Boolean = false,
    val analysisChunkCount: Int = 0, val analysisResults: List<AnalysisHit> = emptyList(), val isIndexing: Boolean = false,
    val saveMessage: String? = null, val hasWeReadKey: Boolean = false, val isSyncing: Boolean = false,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = LibraryRepository(AppDatabase.get(application).libraryDao(), WeReadGateway.create())
    private val apiKeyStore = ApiKeyStore(application)
    private val _uiState = MutableStateFlow(MainUiState(hasWeReadKey = apiKeyStore.getWeReadKey() != null))
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(repository.books, repository.thoughts, repository.analysisChunkCount) { books, thoughts, count ->
                val mappedBooks = books.map { Book(it.id, it.title, it.localUri.orEmpty(), it.readingProgress, it.author, it.source, it.highlightCount, it.reflectionCount) }
                val mappedThoughts = thoughts.map { Thought(it.id, it.content, it.source, it.mood, formatDate(it.createdAt)) }
                Triple(mappedBooks, mappedThoughts, count)
            }.collect { (books, thoughts, count) -> _uiState.update { it.copy(books = books, thoughts = thoughts, analysisChunkCount = count, selectedBook = it.selectedBook?.let { selected -> books.find { book -> book.id == selected.id } } ?: books.firstOrNull()) } }
        }
        rebuildAnalysisIndex()
    }

    fun saveThought(content: String, source: String, mood: String) {
        if (content.isBlank()) return
        viewModelScope.launch { repository.addThought(content.trim(), source.ifBlank { "随想" }, mood); message("已保存到本地数据库") }
    }

    fun importBook(uri: String, title: String) { viewModelScope.launch { repository.addLocalBook(uri, title); message("《$title》已加入本地书架") } }
    fun selectBook(book: Book) {
        _uiState.update { it.copy(selectedBook = book, isLoadingBook = true, highlights = emptyList(), reflections = emptyList()) }
        viewModelScope.launch {
            val highlights = repository.getHighlights(book.id).map { Highlight(it.id, it.chapterTitle.ifBlank { "未分类章节" }, it.text, formatUnixDate(it.createdAt)) }
            val reflections = repository.getReflections(book.id).map { Reflection(it.id, it.chapterTitle.ifBlank { "全书想法" }, it.content, it.highlightText, formatUnixDate(it.createdAt)) }
            _uiState.update { current -> if (current.selectedBook?.id == book.id) current.copy(highlights = highlights, reflections = reflections, isLoadingBook = false) else current }
        }
    }
    fun consumeMessage() { _uiState.update { it.copy(saveMessage = null) } }

    fun connectAndTestWeRead(apiKey: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            runCatching { repository.testWeReadConnection(apiKey.trim()); apiKeyStore.saveWeReadKey(apiKey.trim()) }
                .onSuccess { _uiState.update { it.copy(hasWeReadKey = true, isSyncing = false, saveMessage = "微信读书连接成功") } }
                .onFailure { error -> _uiState.update { it.copy(isSyncing = false, saveMessage = "连接失败：${error.message ?: "请检查 API Key 和网络"}") } }
        }
    }

    fun syncWeRead() {
        val key = apiKeyStore.getWeReadKey() ?: return message("请先连接微信读书")
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            runCatching { repository.syncWeRead(key) }
                .onSuccess { result -> _uiState.update { it.copy(isSyncing = false, saveMessage = "同步完成：${result.bookCount} 本书、${result.highlightCount} 条划线、${result.reflectionCount} 个想法") } }
                .onFailure { error -> _uiState.update { it.copy(isSyncing = false, saveMessage = "同步失败：${error.message ?: "未知错误"}") } }
        }
    }

    fun disconnectWeRead() { apiKeyStore.clear(); _uiState.update { it.copy(hasWeReadKey = false, saveMessage = "已断开微信读书，本地数据仍然保留") } }
    fun rebuildAnalysisIndex() {
        viewModelScope.launch {
            _uiState.update { it.copy(isIndexing = true) }
            runCatching { repository.rebuildAnalysisIndex() }
                .onSuccess { count -> _uiState.update { it.copy(isIndexing = false, saveMessage = "本地分析索引已更新：$count 个片段") } }
                .onFailure { error -> _uiState.update { it.copy(isIndexing = false, saveMessage = "索引失败：${error.message ?: "未知错误"}") } }
        }
    }

    fun searchLocalAnalysis(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            val results = repository.searchAnalysis(query).map { AnalysisHit(it.sourceType, it.bookTitle, it.chapterTitle, it.content) }
            _uiState.update { it.copy(analysisResults = results, saveMessage = if (results.isEmpty()) "没有找到包含“$query”的原文" else null) }
        }
    }
    private fun message(value: String) { _uiState.update { it.copy(saveMessage = value) } }
    private fun formatDate(epochMillis: Long): String = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("M 月 d 日"))
    private fun formatUnixDate(seconds: Long): String = if (seconds <= 0) "" else Instant.ofEpochSecond(seconds).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
}
