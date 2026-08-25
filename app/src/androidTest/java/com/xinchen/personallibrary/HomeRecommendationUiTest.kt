package com.xinchen.personallibrary

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.xinchen.personallibrary.ui.Book
import com.xinchen.personallibrary.ui.HomeRecommendation
import com.xinchen.personallibrary.ui.HomeScreen
import com.xinchen.personallibrary.ui.Highlight
import com.xinchen.personallibrary.ui.HighlightArchiveScreen
import com.xinchen.personallibrary.ui.ReaderScreen
import com.xinchen.personallibrary.ui.RelatedBookCard
import com.xinchen.personallibrary.ui.theme.XinchenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class HomeRecommendationUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun homeShowsThreeExplainableRecommendationsAndNoFourthCard() {
        val recommendations = (1..3).map { index ->
            HomeRecommendation(
                id = "recommendation:$index",
                book = Book(id = "book:$index", title = "推荐书 $index", uri = ""),
                fitType = if (index == 1) "CONTINUE" else "EXPLORE",
                score = 80f - index,
                reasonNow = "因为你最近持续关注关系与边界。",
                matchedTopics = listOf("关系", "边界"),
                caveat = "",
            )
        }

        composeRule.setContent {
            XinchenTheme {
                HomeScreen(
                    books = emptyList(),
                    thoughts = emptyList(),
                    activityTimestamps = emptyList(),
                    recommendations = recommendations,
                    personalizationReady = true,
                    timelineLoading = false,
                    onRefreshRecommendations = {},
                    onFeedback = { _, _ -> },
                    onOpenRecommendation = {},
                    onNavigate = {},
                )
            }
        }

        composeRule.onNodeWithText("此刻推荐").assertIsDisplayed()
        composeRule.onAllNodesWithText("为什么是现在", useUnmergedTree = true).assertCountEquals(3)
        composeRule.onAllNodesWithText("因为你最近持续关注关系与边界。", useUnmergedTree = true).assertCountEquals(3)
        composeRule.onAllNodesWithText("推荐书 4", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("暂时不看", useUnmergedTree = true).assertCountEquals(3)
        composeRule.onAllNodesWithText("不感兴趣", useUnmergedTree = true).assertCountEquals(3)
    }

    @Test
    fun homeRequiresTimelineBeforeShowingPersonalizedRecommendations() {
        composeRule.setContent {
            XinchenTheme {
                HomeScreen(
                    books = listOf(Book("book:1", "未读书", "")),
                    thoughts = emptyList(),
                    activityTimestamps = emptyList(),
                    recommendations = emptyList(),
                    personalizationReady = false,
                    timelineLoading = false,
                    onRefreshRecommendations = {},
                    onFeedback = { _, _ -> },
                    onOpenRecommendation = {},
                    onNavigate = {},
                )
            }
        }

        composeRule.onNodeWithText("先建立思想时间轴").assertIsDisplayed()
        composeRule.onNodeWithText("前往时间轴 →").assertIsDisplayed()
        composeRule.onAllNodesWithText("此刻推荐").assertCountEquals(0)
    }

    @Test
    fun readerShowsPersistentRelationViewWithEvidenceAndUncertainty() {
        val source = Book("book:source", "亲密关系", "", author = "作者甲")
        val related = RelatedBookCard(
            book = Book("book:target", "自由论", "", author = "作者乙"),
            relationType = "SHARED_TOPIC",
            summary = "两本书都讨论关系中的自由与责任。",
            commonPoints = "本书：关系需要边界。\n关联书：自由伴随责任。",
            conflictingPoints = "本地证据尚不足以确认两本书存在观点冲突。",
            confidence = .8f,
        )
        composeRule.setContent {
            XinchenTheme {
                ReaderScreen(source, null, emptyList(), emptyList(), listOf(related), false, {}, {}, {})
            }
        }

        composeRule.onNodeWithText("关联 1").performClick()
        composeRule.onNodeWithText("自由论").assertIsDisplayed()
        composeRule.onNodeWithText("关联观点").assertIsDisplayed()
        composeRule.onNodeWithText("不同可能性").assertIsDisplayed()
        composeRule.onNodeWithText("本地证据尚不足以确认两本书存在观点冲突。").assertIsDisplayed()
    }

    @Test
    fun recommendedBookDetailShowsOneUserFacingExplanation() {
        val book = Book("book:new", "边界练习册", "", author = "测试作者", readingState = "UNREAD")
        val explanation = "你最近正在重新理解关系中的边界与行动。这本尚未读过的书提供了可练习的切入点，但不会预先替你下结论；可以先从最贴近当前困惑的章节开始，再判断它是否适合你。"
        val recommendation = HomeRecommendation("recommendation:new", book, "EXPLORE", .8f, explanation, listOf("关系", "边界"), "本地还没有这本书的笔记。")

        composeRule.setContent {
            XinchenTheme {
                ReaderScreen(book, recommendation, emptyList(), emptyList(), emptyList(), false, {}, {}, {})
            }
        }

        composeRule.onNodeWithText("为什么此刻推荐给你").assertIsDisplayed()
        composeRule.onNodeWithText(explanation).assertIsDisplayed()
        composeRule.onAllNodesWithText("FACT", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun dashboardMetricsOpenTheMatchingArchive() {
        var route = ""
        composeRule.setContent {
            XinchenTheme {
                HomeScreen(
                    books = listOf(Book("book:1", "测试书", "", highlightCount = 2, reflectionCount = 1)),
                    thoughts = emptyList(),
                    activityTimestamps = emptyList(),
                    recommendations = emptyList(),
                    personalizationReady = false,
                    timelineLoading = false,
                    onRefreshRecommendations = {},
                    onFeedback = { _, _ -> },
                    onOpenRecommendation = {},
                    onNavigate = { route = it },
                )
            }
        }

        composeRule.onNodeWithText("书架").performClick()
        assertEquals("library", route)
        composeRule.onNodeWithText("划线").performClick()
        assertEquals("highlights", route)
        composeRule.onNodeWithText("想法").performClick()
        assertEquals("thoughts", route)
    }

    @Test
    fun highlightArchiveReturnsToTheOwningBook() {
        var openedBookId = ""
        composeRule.setContent {
            XinchenTheme {
                HighlightArchiveScreen(
                    listOf(Highlight("h:1", "第一章", "一条跨书可浏览的原文", "2026-08-25", "book:1", "测试书")),
                ) { openedBookId = it }
            }
        }

        composeRule.onNodeWithText("一条跨书可浏览的原文", substring = true).assertIsDisplayed().performClick()
        assertEquals("book:1", openedBookId)
    }

    @Test
    fun readerActionsStayBelowTabsAndAboveBookContent() {
        composeRule.setContent {
            XinchenTheme {
                ReaderScreen(
                    Book("book:1", "测试书", ""),
                    null,
                    listOf(Highlight("h:1", "第一章", "目标原文", "2026-08-25")),
                    emptyList(),
                    emptyList(),
                    false,
                    {},
                    {},
                    {},
                )
            }
        }

        val tabTop = composeRule.onNodeWithText("划线 1").fetchSemanticsNode().boundsInRoot.top
        val actionTop = composeRule.onNodeWithText("✦ 围绕本书问 AI").fetchSemanticsNode().boundsInRoot.top
        val contentTop = composeRule.onNodeWithText("目标原文", substring = true).fetchSemanticsNode().boundsInRoot.top
        assertTrue(actionTop > tabTop)
        assertTrue(actionTop < contentTop)
    }
}
