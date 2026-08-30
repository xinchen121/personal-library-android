package com.xinchen.personallibrary.data

import org.junit.Assert.assertEquals
import org.junit.Test

class BookshelfOrderTest {
    private data class B(val title: String, val progress: Float, val notes: Int, val touched: Long)

    @Test
    fun readBooksComeBeforeUntouchedOnesAndNotesBreakTies() {
        val books = listOf(
            B("没读过的新书", 0f, 0, 99),
            B("读了一点的旧书", 0.1f, 2, 1),
            B("读了很多的旧书", 0.2f, 30, 1),
            B("读完了的最近书", 1f, 1, 50),
        )
        val sorted = BookshelfOrder.sort(books, { it.progress }, { it.notes }, { it.touched }, { it.title })
        assertEquals(listOf("读了很多的旧书", "读了一点的旧书", "读完了的最近书", "没读过的新书"), sorted.map { it.title })
    }
}
