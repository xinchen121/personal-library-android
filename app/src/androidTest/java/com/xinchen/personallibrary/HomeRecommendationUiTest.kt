package com.xinchen.personallibrary

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.xinchen.personallibrary.ui.Book
import com.xinchen.personallibrary.ui.HomeRecommendation
import com.xinchen.personallibrary.ui.HomeScreen
import com.xinchen.personallibrary.ui.theme.XinchenTheme
import org.junit.Rule
import org.junit.Test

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
                    onRefreshRecommendations = {},
                    onOpenRecommendation = {},
                    onNavigate = {},
                )
            }
        }

        composeRule.onNodeWithText("此刻推荐").assertIsDisplayed()
        composeRule.onAllNodesWithText("为什么是现在", useUnmergedTree = true).assertCountEquals(3)
        composeRule.onAllNodesWithText("因为你最近持续关注关系与边界。", useUnmergedTree = true).assertCountEquals(3)
        composeRule.onAllNodesWithText("推荐书 4", useUnmergedTree = true).assertCountEquals(0)
    }
}
