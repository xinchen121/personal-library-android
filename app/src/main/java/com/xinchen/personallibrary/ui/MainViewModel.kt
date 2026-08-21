package com.xinchen.personallibrary.ui

import androidx.lifecycle.ViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class Thought(
    val id: Long,
    val content: String,
    val source: String,
    val mood: String,
    val date: String,
)

data class Book(val id: Long, val title: String, val uri: String, val progress: Float = 0f)

data class MainUiState(
    val thoughts: List<Thought> = sampleThoughts,
    val books: List<Book> = sampleBooks,
    val selectedBook: Book? = sampleBooks.first(),
    val saveMessage: String? = null,
)

class MainViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    fun saveThought(content: String, source: String, mood: String) {
        if (content.isBlank()) return
        val thought = Thought(
            id = System.currentTimeMillis(),
            content = content.trim(),
            source = source.ifBlank { "随想" },
            mood = mood,
            date = LocalDate.now().format(DateTimeFormatter.ofPattern("M 月 d 日")),
        )
        _uiState.update { it.copy(thoughts = listOf(thought) + it.thoughts, saveMessage = "已保存到思想库") }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(saveMessage = null) }
    }

    fun importBook(uri: String, title: String) {
        val book = Book(System.currentTimeMillis(), title, uri)
        _uiState.update { it.copy(books = listOf(book) + it.books, selectedBook = book, saveMessage = "《$title》已加入本地书架") }
    }

    fun selectBook(book: Book) {
        _uiState.update { it.copy(selectedBook = book) }
    }
}

private val sampleThoughts = listOf(
    Thought(1, "我开始认真搭建自己的思想图书馆。", "产品构想", "坚定", "今天"),
    Thought(2, "真正重要的不是收集，而是重新连接。", "阅读", "平静", "8 月 18 日"),
    Thought(3, "那天在海边，我感到从未有过的雀跃。", "海边", "雀跃", "8 月 12 日"),
)

private val sampleBooks = listOf(
    Book(1, "悉达多", "sample://siddhartha", 0.37f),
    Book(2, "月亮与六便士", "sample://moon", 0.12f),
)
