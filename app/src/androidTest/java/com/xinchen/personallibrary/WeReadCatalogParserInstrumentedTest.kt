package com.xinchen.personallibrary

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xinchen.personallibrary.data.WeReadCatalogParser
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WeReadCatalogParserInstrumentedTest {
    @Test
    fun parsesFullShelfAndReadingStates() {
        val catalog = WeReadCatalogParser.parseShelf(
            JSONObject(
                """{
                    "books":[
                        {"bookId":"unread","title":"未读书","cover":"https://img/unread","finishReading":0,"readUpdateTime":0},
                        {"bookId":"started","title":"在读书","finishReading":0,"readUpdateTime":1800000000},
                        {"bookId":"finished","title":"读完书","finishReading":1,"readUpdateTime":1800000000}
                    ],
                    "albums":[{"albumInfo":{"albumId":"audio","name":"有声书"},"albumInfoExtra":{"lectureReadUpdateTime":0}}],
                    "mp":{"name":"文章收藏"}
                }""",
            ),
            1_800_000_000_000L,
        )

        assertEquals(5, catalog.visibleItemCount)
        assertEquals("UNREAD", catalog.books.first { it.id == "weread:unread" }.readingState)
        assertEquals("STARTED", catalog.books.first { it.id == "weread:started" }.readingState)
        assertEquals("FINISHED", catalog.books.first { it.id == "weread:finished" }.readingState)
        assertEquals("weread_album", catalog.books.first { it.id == "weread-album:audio" }.source)
    }

    @Test
    fun discoveryExcludesShelfAndNonElectronicItems() {
        val candidates = WeReadCatalogParser.parseRecommendationCandidates(
            JSONObject(
                """{"books":[
                    {"bookId":"owned","title":"书架已有","type":0},
                    {"bookId":"new","title":"候选新书","type":0,"intro":"关系与边界","reason":"因为你关注关系"},
                    {"bookId":"audio","title":"音频","type":1}
                ]}""",
            ),
            setOf("weread:owned"),
            1_800_000_000_000L,
        )

        assertEquals(listOf("weread:new"), candidates.map { it.id })
        assertEquals("关系与边界", candidates.single().intro)
        assertFalse(candidates.any { it.id == "weread:owned" })
        assertTrue(candidates.single().discoveryReason.isNotBlank())
    }
}
