package com.xinchen.personallibrary.data

/**
 * 书架与“正在阅读”的展示顺序：你在意的书排前面。
 * 规则（从上到下）：读过的（进度>0）→ 笔记多的 → 最近有阅读动静的 → 书名。
 */
object BookshelfOrder {
    fun <T> sort(books: List<T>, progress: (T) -> Float, noteCount: (T) -> Int, lastActiveAt: (T) -> Long, title: (T) -> String): List<T> =
        books.sortedWith(
            compareByDescending<T> { progress(it) > 0f }
                .thenByDescending { noteCount(it) }
                .thenByDescending { lastActiveAt(it) }
                .thenBy { title(it) },
        )
}
