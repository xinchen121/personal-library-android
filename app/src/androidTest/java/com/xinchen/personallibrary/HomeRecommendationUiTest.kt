package com.xinchen.personallibrary

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.xinchen.personallibrary.ui.Book
import com.xinchen.personallibrary.ui.HomeRecommendation
import com.xinchen.personallibrary.ui.HomeScreen
import com.xinchen.personallibrary.ui.Highlight
import com.xinchen.personallibrary.ui.HighlightArchiveScreen
import com.xinchen.personallibrary.ui.ReaderScreen
import com.xinchen.personallibrary.ui.RelatedBookCard
import com.xinchen.personallibrary.ui.TimelineOverview
import com.xinchen.personallibrary.ui.TopicTimelineAnalysis
import com.xinchen.personallibrary.ui.DarkLineGallery
import com.xinchen.personallibrary.ui.SettingsScreen
import com.xinchen.personallibrary.data.TimelineDarkLineCatalog
import com.xinchen.personallibrary.data.TimelineDarkLineEntry
import com.xinchen.personallibrary.data.TimelineDarkLineFinding
import com.xinchen.personallibrary.data.TimelineEvidence
import com.xinchen.personallibrary.data.TimelineFinding
import com.xinchen.personallibrary.data.TimelinePeriod
import com.xinchen.personallibrary.ui.theme.XinchenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class HomeRecommendationUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun homeRecommendationsStartCollapsedAndOpenOneExplanationOnDemand() {
        var openedBookId = ""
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
                    onOpenRecommendation = { openedBookId = it.book.id },
                    onNavigate = {},
                )
            }
        }

        composeRule.onNodeWithText("此刻推荐").assertIsDisplayed()
        composeRule.onAllNodesWithText("点击查看为什么推荐 ↓", useUnmergedTree = true).assertCountEquals(3)
        composeRule.onAllNodesWithText("为什么是现在", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("因为你最近持续关注关系与边界。", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("推荐书 4", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onNodeWithText("推荐书 1").performClick()
        composeRule.onAllNodesWithText("为什么是现在", useUnmergedTree = true).assertCountEquals(1)
        composeRule.onAllNodesWithText("因为你最近持续关注关系与边界。", useUnmergedTree = true).assertCountEquals(1)
        composeRule.onAllNodesWithText("暂时不看", useUnmergedTree = true).assertCountEquals(1)
        composeRule.onAllNodesWithText("不感兴趣", useUnmergedTree = true).assertCountEquals(1)
        composeRule.onNodeWithText("查看这本书 →").performClick()
        assertEquals("book:1", openedBookId)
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
    fun emptyLibraryStillOffersDirectThoughtCapture() {
        var route = ""
        composeRule.setContent {
            XinchenTheme {
                HomeScreen(
                    books = emptyList(),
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

        composeRule.onNodeWithText("记录想法").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("record", route)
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

    @Test
    fun timelineOverviewExplainsWhyWithoutExposingInternalLayers() {
        val period = timelinePeriod()
        composeRule.setContent { XinchenTheme { TimelineOverview(listOf(period), null, false, {}) } }

        composeRule.onNodeWithText("你开始把注意力从寻找标准答案，转向建立自己的关系边界。").assertIsDisplayed()
        composeRule.onNodeWithText("总览大厅").assertIsDisplayed()
        composeRule.onNodeWithText("2026 年 1 月").assertIsDisplayed()
        composeRule.onNodeWithText("主线 · 关系").assertIsDisplayed()
        composeRule.onNodeWithText("次要 · 价值观 · 自我成长").assertIsDisplayed()
        composeRule.onNodeWithText("1 条有效记录 · 谨慎版小传").assertIsDisplayed()
        composeRule.onAllNodesWithText("事实层", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onNodeWithText("查看本月依据  ↓").performClick()
        composeRule.onNodeWithText("为什么这样判断").fetchSemanticsNode()
        composeRule.onNodeWithText("你明确写下，关系中的承诺不应取消个人边界。").fetchSemanticsNode()
        composeRule.onNodeWithText("这是结合现有记录得到的一种谨慎解释，不是对你的定论。").fetchSemanticsNode()
    }

    @Test
    fun topicTimelineLeadsWithChangeStoryAndExpandsReasons() {
        val first = timelinePeriod(id = "period:1", title = "寻找答案", narrative = "你在反复比较不同关系观点。")
        val last = timelinePeriod(id = "period:2", title = "建立边界", start = "2026-03-01", end = "2026-04-01", narrative = "你开始形成自己的判断。", change = "你不再只寻找标准答案，开始明确自己的边界。")
        composeRule.setContent { XinchenTheme { TopicTimelineAnalysis(setOf("关系"), listOf(first, last)) } }

        composeRule.onNodeWithText("从“寻找答案”走到“建立边界”").assertIsDisplayed()
        composeRule.onNodeWithText("你不再只寻找标准答案，开始明确自己的边界。").assertIsDisplayed()
        composeRule.onAllNodesWithText("查看本月变化的原因  ↓")[0].performClick()
        composeRule.onNodeWithText("你明确写下，关系中的承诺不应取消个人边界。").fetchSemanticsNode()
        composeRule.onAllNodesWithText("AI 推理层", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun darkLineGalleryKeepsFiveRoomsAndShowsMonthlyEvidence() {
        val evidence = TimelineEvidence(7, "我主动为休息保留两个晚上。", "stage3 acceptance", "2026-08-25")
        val selfEntry = TimelineDarkLineEntry(
            "entry:self", "SELF_DIRECTION", "2026-08", "把休息纳入自己的选择",
            "你主动为休息保留时间，开始自己安排投入与恢复的节奏。", "这是这条暗线当前可辨认的起点。",
            .8f, "LOW", 1,
            listOf(TimelineDarkLineFinding("finding:self", "OPINION", "你主动为休息保留了两个晚上。", "CONFIRMED", .9f, listOf(evidence))),
        )
        val valueEntry = TimelineDarkLineEntry(
            "entry:value", "VALUE_ORDER", "2026-08", "重新排列投入与恢复",
            "同一项安排也显示，你开始把恢复精力放进自己的价值排序。", "这是这条暗线当前可辨认的起点。",
            .7f, "LOW", 1,
            listOf(TimelineDarkLineFinding("finding:value", "INFERENCE", "你可能正在重新权衡持续投入与恢复精力。", "PENDING", .7f, listOf(evidence))),
        )
        val lines = TimelineDarkLineCatalog.all.map { line ->
            line.copy(entries = when (line.id) {
                "SELF_DIRECTION" -> listOf(selfEntry)
                "VALUE_ORDER" -> listOf(valueEntry)
                else -> emptyList()
            })
        }
        composeRule.setContent { XinchenTheme { Column(Modifier.verticalScroll(rememberScrollState())) { DarkLineGallery(lines) } } }

        composeRule.onNodeWithText("细流长廊").assertIsDisplayed()
        composeRule.onNodeWithText("自我主导").assertIsDisplayed()
        composeRule.onNodeWithText("情绪调节").assertIsDisplayed()
        composeRule.onNodeWithText("价值秩序").assertIsDisplayed()
        composeRule.onNodeWithText("关系边界").assertIsDisplayed()
        composeRule.onNodeWithText("行动与创造").assertIsDisplayed()
        composeRule.onNodeWithText("把休息纳入自己的选择").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("查看暗线依据  ↓").performClick()
        composeRule.onNodeWithText("2026-08-25 · stage3 acceptance").assertIsDisplayed()
        composeRule.onNodeWithText("价值秩序").performScrollTo().performClick()
        composeRule.onNodeWithText("重新排列投入与恢复").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("1 条暗线依据 · 谨慎记录").assertIsDisplayed()
    }

    @Test
    fun darkLineGalleryOpensTheFirstRoomWithEvidenceAndLinksFromAnEmptyRoom() {
        val emotionEntry = TimelineDarkLineEntry(
            "entry:emotion", "EMOTION_REGULATION", "2026-08", "看见担心而不被它牵走",
            "你辨认出了对失去动力的担心，也保留了休息安排。", "这是这条暗线当前可辨认的起点。",
            .8f, "LOW", 1,
            listOf(TimelineDarkLineFinding("finding:emotion", "OPINION", "你写下了对失去动力的担心。", "CONFIRMED", .9f, emptyList())),
        )
        val lines = TimelineDarkLineCatalog.all.map { line ->
            line.copy(entries = if (line.id == "EMOTION_REGULATION") listOf(emotionEntry) else emptyList())
        }
        composeRule.setContent { XinchenTheme { Column(Modifier.verticalScroll(rememberScrollState())) { DarkLineGallery(lines) } } }

        composeRule.onNodeWithText("看见担心而不被它牵走").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("自我主导").performScrollTo().performClick()
        composeRule.onNodeWithText("只有当前的“自我主导”还没有记录；“情绪调节”等暗线已经有可阅读的月份。").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("查看已有记录：情绪调节").performClick()
        composeRule.onNodeWithText("看见担心而不被它牵走").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun darkLineGalleryShowsEvidenceRejectionAndOffersRetry() {
        composeRule.setContent {
            XinchenTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    DarkLineGallery(
                        TimelineDarkLineCatalog.all,
                        notice = "AI 返回的暗线没有通过证据校验，已安全拦截，没有把书摘或其他非用户表达写成你的观点。请重新生成。",
                    )
                }
            }
        }

        composeRule.onNodeWithText("暗线生成状态").assertIsDisplayed()
        composeRule.onNodeWithText("AI 返回的暗线没有通过证据校验，已安全拦截，没有把书摘或其他非用户表达写成你的观点。请重新生成。").assertIsDisplayed()
        composeRule.onNodeWithText("重新生成细流长廊").assertIsDisplayed()
    }

    @Test
    fun settingsSavesCustomDisplayName() {
        var saved = ""
        composeRule.setContent {
            XinchenTheme {
                SettingsScreen(
                    connected = false,
                    hasAiApiKey = false,
                    syncing = false,
                    selectedModelId = "xiaomi",
                    displayName = "新晨",
                    onSaveDisplayName = { saved = it },
                    onSelectModel = {},
                    onSaveAiProviderKey = {},
                    onClearAiProviderKey = {},
                    isTestingAi = false,
                    onTestAiConnection = {},
                    onConnect = {},
                    onSync = {},
                    onDisconnect = {},
                    onOpenProfile = {},
                )
            }
        }

        composeRule.onNodeWithText("新晨").performTextReplacement("小林")
        composeRule.onNodeWithText("保存称呼").performClick()
        assertEquals("小林", saved)
    }

    @Test
    fun settingsRequestsAndSavesTheSelectedModelApiKey() {
        var savedKey = ""
        composeRule.setContent {
            XinchenTheme {
                SettingsScreen(
                    connected = false,
                    hasAiApiKey = false,
                    syncing = false,
                    selectedModelId = "deepseek",
                    displayName = "新晨",
                    onSaveDisplayName = {},
                    onSelectModel = {},
                    onSaveAiProviderKey = { savedKey = it },
                    onClearAiProviderKey = {},
                    isTestingAi = false,
                    onTestAiConnection = {},
                    onConnect = {},
                    onSync = {},
                    onDisconnect = {},
                    onOpenProfile = {},
                )
            }
        }

        composeRule.onNodeWithText("尚未配置 DeepSeek").assertIsDisplayed()
        composeRule.onNodeWithText("DeepSeek API Key").performTextReplacement("sk-real-device-key")
        composeRule.onNodeWithText("保存 API Key").performClick()
        assertEquals("sk-real-device-key", savedKey)
    }

    private fun timelinePeriod(
        id: String = "period:current",
        title: String = "建立边界",
        start: String = "2026-01-01",
        end: String = "2026-02-01",
        narrative: String = "你开始把注意力从寻找标准答案，转向建立自己的关系边界。",
        change: String = "这是当前记录中能够辨认出的起点。",
    ) = TimelinePeriod(
        id, start, end, title, "更重视自己的判断", "逐渐形成边界意识。", .8f, setOf("关系"),
        listOf(
            TimelineFinding("finding:1", "关系", "OPINION", "你明确写下，关系中的承诺不应取消个人边界。", "CONFIRMED", .9f, listOf(TimelineEvidence(1, "关系中的承诺不应取消个人边界。", "《亲密关系》 · 边界", "2026-01-10"))),
            TimelineFinding("finding:2", "关系", "INFERENCE", "你可能正在建立更清晰的边界。", "PENDING", .6f, emptyList()),
        ),
        narrative,
        change,
        "2026-01",
        "关系",
        setOf("价值观", "自我成长"),
        "LOW",
        1,
    )
}
