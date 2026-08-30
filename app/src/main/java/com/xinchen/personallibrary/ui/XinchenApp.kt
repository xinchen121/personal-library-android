package com.xinchen.personallibrary.ui

import android.content.Intent
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.xinchen.personallibrary.data.BookshelfOrder
import com.xinchen.personallibrary.data.ViewpointCandidate
import com.xinchen.personallibrary.data.ViewpointEvolutionPolicy
import com.xinchen.personallibrary.infrastructure.local.ViewpointChangeEntity
import com.xinchen.personallibrary.data.TimelinePeriod
import com.xinchen.personallibrary.data.TimelineDarkLine
import com.xinchen.personallibrary.data.TimelineDarkLineEntry
import com.xinchen.personallibrary.data.TimelineDarkLineFinding
import com.xinchen.personallibrary.data.TimelineNarratives
import com.xinchen.personallibrary.data.AiModels
import coil.compose.AsyncImage
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

private val Ink = Color(0xFF344A78)
private val Cream = Color(0xFFF3F5FA)
private val Gold = Color(0xFFE07A5F)
private val Muted = Color(0xFF66728A)
private val Line = Color(0xFFDDE2EE)
private val Faint = Color(0xFFA7B0C2)
private val SoftBlue = Color(0xFFE8EDF8)
private val SoftCoral = Color(0xFFFFECE7)
private val SoftPurple = Color(0xFFEEEAF8)

private data class Destination(val route: String, val label: String, val symbol: String)

private val destinations = listOf(
    Destination("home", "首页", "⌂"), Destination("library", "书架", "▤"),
    Destination("timeline", "时间轴", "⌁"), Destination("ai", "AI", "✦"),
    Destination("settings", "设置", "⚙"),
)

@Composable
fun XinchenApp(viewModel: MainViewModel = viewModel()) {
    val navController = rememberNavController()
    val state by viewModel.uiState.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route ?: "home"

    LaunchedEffect(state.saveMessage) {
        state.saveMessage?.let {
            snackbar.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Cream,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar(containerColor = Color(0xFFFCFDFF)) {
                destinations.forEach { destination ->
                    NavigationBarItem(
                        selected = currentRoute == destination.route ||
                            (destination.route == "library" && currentRoute in setOf("highlights", "thoughts")) ||
                            (destination.route == "ai" && currentRoute == "ai_retrieval"),
                        onClick = {
                            navController.navigate(destination.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Text(destination.symbol, fontSize = 20.sp) },
                        label = { Text(destination.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Ink,
                            selectedTextColor = Ink,
                            indicatorColor = Line,
                            unselectedIconColor = Faint,
                            unselectedTextColor = Muted,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        NavHost(navController, startDestination = "home", Modifier.padding(padding)) {
            composable("home") { HomeScreen(state.books, state.thoughts, state.activityTimestamps, state.homeRecommendations, state.personalizationReady, state.isTimelineLoading, viewModel::refreshRecommendations, { recommendation, action -> viewModel.feedbackRecommendation(recommendation, action) }, { recommendation -> viewModel.selectRecommendedBook(recommendation); navController.navigate("reader") }, { book -> viewModel.selectBook(book); navController.navigate("reader") }, onNavigate = navController::navigate, displayName = state.displayName, dailyRecall = state.dailyRecall) }
            composable("library") { LibraryScreen(state.books, viewModel::importBook) { book -> viewModel.selectBook(book); navController.navigate("reader") } }
            composable("highlights") { HighlightArchiveScreen(state.libraryHighlights) { bookId -> state.books.find { it.id == bookId }?.let { viewModel.selectBook(it); navController.navigate("reader") } } }
            composable("thoughts") { ThoughtArchiveScreen(state.libraryReflections, state.thoughts) { bookId -> state.books.find { it.id == bookId }?.let { viewModel.selectBook(it); navController.navigate("reader") } } }
            composable("reader") { ReaderScreen(state.selectedBook, state.selectedRecommendation, state.highlights, state.reflections, state.relatedBooks, state.isLoadingBook, { related -> viewModel.selectBook(related.book) }, { book -> viewModel.setAiBookContext(book); navController.navigate("ai") }) { navController.navigate("record") } }
            composable("record") { RecordScreen(onSave = viewModel::saveThought) }
            composable("timeline") { TimelineScreen(state.timelinePeriods, state.timelineDarkLines, state.timelineDarkLineNotice, state.isTimelineLoading, viewModel::refreshTimeline, state.viewpointCandidates, state.viewpointConfirmed, state.isViewpointLoading, viewModel::confirmViewpointChange, { candidate -> viewModel.dismissViewpointCandidate(candidate) }) }
            composable("ai") { AiScreen(state.embeddedChunkCount, state.chatMessages, state.pendingUserMessage, state.aiAnswer, state.answerUncertainty, state.answerMode, state.aiError, state.isAnswering, state.activeToolName, state.retrievalTrace.isNotEmpty() || state.toolTrace.isNotEmpty() || state.agentTrace.isNotEmpty(), AiModels.find(state.selectedAiModelId).displayName, state.aiContextBook, viewModel::clearAiBookContext, viewModel::semanticSearch, viewModel::endConversation, { citationId -> viewModel.selectCitation(citationId); navController.navigate("citation_detail") }, { navController.navigate("ai_retrieval") }, state.personalizationReady, state.hasWeReadKey, state.hasAiApiKey, state.isSyncing, state.isTimelineLoading, viewModel::syncWeRead, viewModel::refreshTimeline, { navController.navigate("settings") }) }
            composable("citation_detail") { CitationDetailScreen(state.selectedCitation, state.isCitationLoading) { navController.popBackStack() } }
            composable("ai_retrieval") { RetrievalTraceScreen(state.retrievalQuery, state.agentTrace, state.toolTrace, state.retrievalTrace, state.sentEvidenceCount, state.sentProfileCount, state.sentRecentMessageCount, AiModels.find(state.selectedAiModelId).displayName) { navController.popBackStack() } }
            composable("profile") { ProfileScreen(state.profileClaims, { profile -> viewModel.selectProfile(profile); navController.navigate("profile_detail") }, state.displayName) }
            composable("profile_detail") { ProfileDetailScreen(state.selectedProfile, state.isProfileLoading, viewModel::confirmProfile, viewModel::rejectProfile, viewModel::deleteProfile) { navController.popBackStack() } }
            composable("settings") { SettingsScreen(state.hasWeReadKey, state.hasAiApiKey, state.isSyncing, state.selectedAiModelId, state.displayName, viewModel::saveDisplayName, viewModel::selectAiModel, viewModel::saveAiProviderKey, viewModel::clearAiProviderKey, viewModel::connectAndTestWeRead, viewModel::syncWeRead, viewModel::disconnectWeRead) { navController.navigate("profile") } }
        }
    }
}

@Composable
private fun Page(title: String, eyebrow: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 20.dp)) {
        Text(eyebrow.uppercase(), color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Text(title, color = Ink, fontSize = 27.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 5.dp))
        Text(subtitle, color = Muted, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 5.dp))
        content()
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
internal fun HomeScreen(books: List<Book>, thoughts: List<Thought>, activityTimestamps: List<Long>, recommendations: List<HomeRecommendation>, personalizationReady: Boolean, timelineLoading: Boolean, onRefreshRecommendations: () -> Unit, onFeedback: (HomeRecommendation, String) -> Unit, onOpenRecommendation: (HomeRecommendation) -> Unit, onOpenBook: (Book) -> Unit = {}, onNavigate: (String) -> Unit, displayName: String = "新晨", dailyRecall: RecallCard? = null) = Page("我的阅读看板", "$displayName · 个性化图书馆", "阅读、划线与思考，都在这里慢慢留下轨迹。") {
    val highlights = books.sumOf { it.highlightCount }
    val reflections = books.sumOf { it.reflectionCount } + thoughts.size
    dailyRecall?.let { recall ->
        Card(Modifier.fillMaxWidth().padding(top = 16.dp), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFF1E8D3))) {
            Column(Modifier.padding(17.dp)) {
                Text("过去的你 · ${recall.date}", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(recall.content, color = Ink, fontSize = 14.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 8.dp))
                Text(if (recall.bookTitle.isNotBlank()) "当时你正在读《${recall.bookTitle}》 · ${recall.kindLabel}" else "当时留下的${recall.kindLabel}", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
                Row(Modifier.fillMaxWidth().padding(top = 11.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    if (recall.bookId.isNotBlank()) {
                        val book = books.find { it.id == recall.bookId }
                        if (book != null) Button(onClick = { onOpenBook(book) }, shape = RoundedCornerShape(11.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 13.dp, vertical = 6.dp), colors = ButtonDefaults.buttonColors(containerColor = Ink)) { Text("查看当时记录", fontSize = 12.sp) }
                    }
                    Button(onClick = { onNavigate("record") }, shape = RoundedCornerShape(11.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 13.dp, vertical = 6.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEFE9DC))) { Text("补充现在的想法", fontSize = 12.sp, color = Ink) }
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DashboardMetric("书架", "${books.size}", "本", SoftBlue, Modifier.weight(1f)) { onNavigate("library") }
        DashboardMetric("划线", "$highlights", "条", SoftPurple, Modifier.weight(1f)) { onNavigate("highlights") }
        DashboardMetric("想法", "$reflections", "条", SoftCoral, Modifier.weight(1f)) { onNavigate("thoughts") }
    }
    PersonalizationRecommendationSection(books.isNotEmpty(), personalizationReady, timelineLoading, recommendations, onRefreshRecommendations, onFeedback, onOpenRecommendation) { onNavigate("timeline") }
    val inProgress = BookshelfOrder.sort(books, { it.progress }, { it.highlightCount + it.reflectionCount }, { it.readUpdateTime }, { it.title }).filter { it.progress > 0f || it.highlightCount + it.reflectionCount > 0 }
    if (inProgress.isNotEmpty()) {
        SectionTitle("正在阅读 · 书封")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            inProgress.take(8).forEach { book ->
                Column(Modifier.width(82.dp).clickable { onOpenBook(book) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    BookCover(book, Modifier.width(72.dp).height(98.dp))
                    Text(book.title, color = Ink, fontSize = 11.sp, maxLines = 1, modifier = Modifier.padding(top = 7.dp))
                    Text("${(book.progress * 100).toInt()}%", color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
    }
    SectionTitle("阅读进度")
    Card(Modifier.fillMaxWidth().border(0.5.dp, Line, RoundedCornerShape(14.dp)), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(16.dp)) {
            if (books.isEmpty()) Text("同步微信读书后，这里会显示你的阅读进度。", color = Faint, fontSize = 13.sp)
            books.take(4).forEach { book ->
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(book.title, color = Ink, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
                    Text("${(book.progress * 100).toInt()}%", color = Muted, fontSize = 11.sp)
                }
                LinearProgressIndicator(progress = { book.progress }, modifier = Modifier.fillMaxWidth().height(7.dp), color = Ink, trackColor = Line)
                Spacer(Modifier.height(11.dp))
            }
        }
    }
    SectionTitle("读书热力图")
    ReadingHeatmap(activityTimestamps)
    SectionTitle("快捷入口")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        QuickAction("＋", "记录想法", "record", onNavigate, Modifier.weight(1f)); QuickAction("⌁", "时间轴", "timeline", onNavigate, Modifier.weight(1f)); QuickAction("✦", "问 AI", "ai", onNavigate, Modifier.weight(1f))
    }
    SectionTitle("最近记录")
    if (thoughts.isEmpty()) Text("还没有个人记录。写下第一条想法后，它会出现在这里。", color = Faint, fontSize = 13.sp)
    thoughts.take(3).forEach { ThoughtCard(it.content, listOf(it.date, it.source).filter(String::isNotBlank).joinToString(" · "), "#${it.mood}") }
}

@Composable
private fun PersonalizationRecommendationSection(
    hasBooks: Boolean,
    ready: Boolean,
    loading: Boolean,
    recommendations: List<HomeRecommendation>,
    onRefresh: () -> Unit,
    onFeedback: (HomeRecommendation, String) -> Unit,
    onOpen: (HomeRecommendation) -> Unit,
    onOpenTimeline: () -> Unit,
) {
    var expandedRecommendationId by rememberSaveable { mutableStateOf<String?>(null) }
    if (hasBooks && !ready) {
        Card(
            Modifier.fillMaxWidth().padding(top = 22.dp).clickable(onClick = onOpenTimeline),
            shape = RoundedCornerShape(21.dp),
            colors = CardDefaults.cardColors(containerColor = Ink),
        ) {
            Column(Modifier.padding(17.dp)) {
                Text(if (loading) "正在建立思想时间轴" else "先建立思想时间轴", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (loading) "分析完成后，才会根据你的月度变化推荐未读书。" else "形成综合画像和月度变化后，这里才会出现真正与你有关的推荐。",
                    color = Color.White,
                    fontSize = 14.sp,
                    lineHeight = 22.sp,
                    modifier = Modifier.padding(top = 7.dp),
                )
                Text("前往时间轴 →", color = Color(0xFFCBD5DF), fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp))
            }
        }
        return
    }
    if (recommendations.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("此刻推荐", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text("换一组", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable(onClick = onRefresh))
    }
    recommendations.forEachIndexed { index, item ->
        val expanded = expandedRecommendationId == item.id
        RecommendationExpandableCard(
            item = item,
            featured = index == 0,
            expanded = expanded,
            onToggle = { expandedRecommendationId = if (expanded) null else item.id },
            onOpen = { onOpen(item) },
            onFeedback = { action -> onFeedback(item, action) },
        )
    }
}

@Composable
private fun RecommendationExpandableCard(
    item: HomeRecommendation,
    featured: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    onFeedback: (String) -> Unit,
) {
    val primary = if (featured) Color.White else Ink
    val secondary = if (featured) Color(0xFFCBD5DF) else Muted
    Card(
        Modifier.fillMaxWidth().padding(bottom = 11.dp),
        shape = RoundedCornerShape(21.dp),
        colors = CardDefaults.cardColors(containerColor = if (featured) Ink else Color.White),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth().clickable(onClick = onToggle), verticalAlignment = Alignment.Top) {
                BookCover(item.book, Modifier.width(62.dp).height(88.dp))
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(if (item.fitType == "CONTINUE") "继续读" else if (item.fitType == "REFLECT") "重新思考" else "探索一下", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(item.book.title, color = primary, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                    Text(if (expanded) "收起推荐理由 ↑" else "点击查看为什么推荐 ↓", color = secondary, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
            if (expanded) {
                Text("为什么是现在", color = secondary, fontSize = 10.sp, modifier = Modifier.padding(top = 13.dp))
                Text(item.reasonNow, color = primary, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 5.dp))
                if (item.matchedTopics.isNotEmpty()) Text(item.matchedTopics.joinToString(" · "), color = Gold, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
                Text("查看这本书 →", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp).clickable(onClick = onOpen))
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("暂时不看", color = secondary, fontSize = 10.sp, modifier = Modifier.clickable { onFeedback("DISMISS") })
                    Text("不感兴趣", color = Gold, fontSize = 10.sp, modifier = Modifier.clickable { onFeedback("NOT_INTERESTED") })
                }
            }
        }
    }
}

@Composable private fun DashboardMetric(label: String, value: String, unit: String, background: Color, modifier: Modifier, onClick: () -> Unit) {
    Card(modifier.clickable(onClick = onClick).border(0.5.dp, Line, RoundedCornerShape(14.dp)), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = background)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 14.dp)) {
            Text(label, color = Muted, fontSize = 11.sp)
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 6.dp)) {
                Text(value, color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Medium)
                Text(unit, color = Faint, fontSize = 10.sp, modifier = Modifier.padding(start = 3.dp, bottom = 3.dp))
            }
        }
    }
}

@Composable
internal fun HighlightArchiveScreen(items: List<Highlight>, onOpenBook: (String) -> Unit) = Page("全部划线", "知识痕迹", "按时间浏览所有书籍中的原文划线，点击可回到对应书籍。") {
    if (items.isEmpty()) EmptyBookContent("还没有可展示的划线")
    items.forEach { item ->
        Card(Modifier.fillMaxWidth().padding(top = 12.dp).clickable(enabled = item.bookId.isNotBlank()) { onOpenBook(item.bookId) }, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(16.dp)) {
                Text(item.bookTitle.ifBlank { "未知书籍" }, color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(item.chapter, color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                Text("“${item.text}”", color = Ink, fontFamily = FontFamily.Serif, fontSize = 16.sp, lineHeight = 25.sp, modifier = Modifier.padding(top = 9.dp))
                Text(item.date, color = Faint, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

@Composable
internal fun ThoughtArchiveScreen(reflections: List<Reflection>, thoughts: List<Thought>, onOpenBook: (String) -> Unit) = Page("全部想法", "思想记录", "汇总读书想法与独立记录，书内想法可点击回到原书。") {
    if (reflections.isEmpty() && thoughts.isEmpty()) EmptyBookContent("还没有可展示的想法")
    reflections.forEach { item ->
        Card(Modifier.fillMaxWidth().padding(top = 12.dp).clickable(enabled = item.bookId.isNotBlank()) { onOpenBook(item.bookId) }, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(16.dp)) {
                Text(item.bookTitle.ifBlank { "读书想法" }, color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(item.chapter, color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                Text(item.content, color = Ink, fontSize = 16.sp, lineHeight = 25.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 9.dp))
                Text(item.date, color = Faint, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
    thoughts.forEach { item -> ThoughtCard(item.content, listOf(item.date, item.source).filter(String::isNotBlank).joinToString(" · "), "#${item.mood}") }
}

@Composable private fun BookCover(book: Book, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(9.dp)
    Box(modifier.clip(shape).background(SoftBlue).border(0.5.dp, Line, shape), contentAlignment = Alignment.Center) {
        if (!book.coverUrl.isNullOrBlank()) {
            AsyncImage(model = book.coverUrl, contentDescription = "《${book.title}》封面", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Text(book.title.take(4), color = Ink, fontFamily = FontFamily.Serif, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(8.dp))
        }
    }
}

@Composable private fun ReadingHeatmap(timestamps: List<Long>) {
    val month = YearMonth.now()
    val zone = ZoneId.systemDefault()
    val counts = timestamps.mapNotNull { raw ->
        runCatching { Instant.ofEpochSecond(if (raw > 10_000_000_000L) raw / 1000 else raw).atZone(zone).toLocalDate() }.getOrNull()
    }.filter { YearMonth.from(it) == month }.groupingBy { it.dayOfMonth }.eachCount()
    val activeDays = counts.size
    val maxCount = counts.values.maxOrNull()?.coerceAtLeast(1) ?: 1
    Card(Modifier.fillMaxWidth().border(0.5.dp, Line, RoundedCornerShape(16.dp)), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${month.year} 年 ${month.monthValue} 月", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("活跃 $activeDays 天", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth().padding(top = 13.dp, bottom = 6.dp)) {
                listOf("一", "二", "三", "四", "五", "六", "日").forEach { Text(it, Modifier.weight(1f), color = Faint, fontSize = 10.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            }
            val offset = LocalDate.of(month.year, month.monthValue, 1).dayOfWeek.value - 1
            val cells = List(offset) { 0 } + (1..month.lengthOfMonth()).toList()
            cells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth().padding(bottom = 5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    week.forEach { day ->
                        val count = counts[day] ?: 0
                        val color = when {
                            day == 0 -> Color.Transparent
                            count == 0 -> Color(0xFFF0F2F7)
                            count.toFloat() / maxCount < .34f -> Color(0xFFC8D2E8)
                            count.toFloat() / maxCount < .67f -> Color(0xFF788EBB)
                            else -> Ink
                        }
                        Box(Modifier.weight(1f).height(30.dp).background(color, RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
                            if (day > 0) Text("$day", color = if (count.toFloat() / maxCount >= .67f) Color.White else Muted, fontSize = 9.sp)
                        }
                    }
                    repeat(7 - week.size) { Spacer(Modifier.weight(1f).height(30.dp)) }
                }
            }
            Text("颜色越深，表示当天产生的划线、读后想法或个人记录越多。", color = Faint, fontSize = 10.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 5.dp))
        }
    }
}

@Composable private fun QuickAction(symbol: String, label: String, route: String, go: (String) -> Unit, modifier: Modifier) {
    Column(modifier.clickable { go(route) }.background(Color.White, RoundedCornerShape(14.dp)).border(0.5.dp, Line, RoundedCornerShape(14.dp)).padding(vertical = 13.dp), horizontalAlignment = Alignment.CenterHorizontally) { Text(symbol, color = Ink, fontSize = 19.sp); Text(label, color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 3.dp)) }
}

@Composable
private fun LibraryScreen(books: List<Book>, onImport: (String, String) -> Unit, onOpen: (Book) -> Unit) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            runCatching { context.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            var name = it.lastPathSegment?.substringAfterLast('/') ?: "未命名书籍"
            context.contentResolver.query(it, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) name = cursor.getString(0)
            }
            onImport(it.toString(), name.substringBeforeLast('.'))
        }
    }
    Page("你的本地图书馆", "书架", "书籍由你导入并保存在手机中，我们只围绕阅读记录成长。") {
        Button(
            onClick = { launcher.launch(arrayOf("application/pdf", "application/epub+zip", "text/plain")) },
            modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Ink),
        ) { Text("＋ 从文件导入书籍", modifier = Modifier.padding(vertical = 4.dp)) }
        SectionTitle("正在阅读")
        BookshelfOrder.sort(books, { it.progress }, { it.highlightCount + it.reflectionCount }, { it.readUpdateTime }, { it.title }).forEach { book ->
            Card(Modifier.fillMaxWidth().padding(bottom = 12.dp).clickable { onOpen(book) }, shape = RoundedCornerShape(19.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                    BookCover(book, Modifier.width(58.dp).height(82.dp))
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(book.title, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("${if (book.source == "weread") "微信读书" else "本地导入"} · 已阅读 ${(book.progress * 100).toInt()}%", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp, bottom = 5.dp))
                        Text("${book.highlightCount} 条划线 · ${book.reflectionCount} 个想法", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(bottom = 9.dp))
                        LinearProgressIndicator(progress = { book.progress }, modifier = Modifier.fillMaxWidth(), color = Gold, trackColor = Color(0xFFEFE9DC))
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReaderScreen(book: Book?, recommendation: HomeRecommendation?, highlights: List<Highlight>, reflections: List<Reflection>, relatedBooks: List<RelatedBookCard>, loading: Boolean, onOpenRelated: (RelatedBookCard) -> Unit, onAskAi: (Book) -> Unit, onWriteThought: () -> Unit) {
    var tab by remember(book?.id) { mutableStateOf("划线") }
    Page(book?.title ?: "书籍详情", book?.author?.ifBlank { "微信读书" } ?: "微信读书", "已阅读 ${((book?.progress ?: 0f) * 100).toInt()}% · ${book?.highlightCount ?: 0} 条划线 · ${book?.reflectionCount ?: 0} 个想法") {
        recommendation?.takeIf { it.book.id == book?.id }?.let { RecommendationExplanationCard(it) }
        ReaderTabs(tab, highlights.size, reflections.size, relatedBooks.size) { tab = it }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            book?.let { current ->
                Button(onClick = { onAskAi(current) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = Gold)) { Text("✦ 围绕本书问 AI", color = Ink, fontSize = 12.sp) }
            }
            Button(onClick = onWriteThought, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = Ink)) { Text("✎ 记录联想", fontSize = 12.sp) }
        }
        if (loading) {
            Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Gold) }
        } else {
            when (tab) {
                "划线" -> ReaderHighlights(highlights)
                "我的想法" -> ReaderReflections(reflections)
                else -> ReaderRelations(relatedBooks, onOpenRelated)
            }
        }
    }
}

@Composable
private fun RecommendationExplanationCard(item: HomeRecommendation) {
    Card(
        Modifier.fillMaxWidth().padding(top = 18.dp),
        shape = RoundedCornerShape(21.dp),
        colors = CardDefaults.cardColors(containerColor = Ink),
    ) {
        Column(Modifier.padding(17.dp)) {
            Text("为什么此刻推荐给你", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(item.reasonNow, color = Color.White, fontSize = 14.sp, lineHeight = 23.sp, modifier = Modifier.padding(top = 9.dp))
            if (item.matchedTopics.isNotEmpty()) {
                Text(item.matchedTopics.joinToString(" · "), color = Color(0xFFCBD5DF), fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp))
            }
            if (item.caveat.isNotBlank()) {
                Text("说明：${item.caveat}", color = Color(0xFFCBD5DF), fontSize = 11.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

@Composable private fun ReaderTabs(selected: String, highlights: Int, reflections: Int, relations: Int, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        listOf("划线" to highlights, "我的想法" to reflections, "关联" to relations).forEach { (name, count) ->
            Text("$name $count", Modifier.weight(1f).clickable { onSelect(name) }.background(if (selected == name) Ink else Color(0xFFEFE9DC), RoundedCornerShape(14.dp)).padding(vertical = 12.dp), color = if (selected == name) Color.White else Ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable private fun ReaderHighlights(items: List<Highlight>) {
    if (items.isEmpty()) EmptyBookContent("这本书暂时没有可展示的划线")
    items.forEach { item ->
        Card(Modifier.fillMaxWidth().padding(top = 12.dp), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(16.dp)) {
                Text(item.chapter, color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("“${item.text}”", color = Ink, fontFamily = FontFamily.Serif, fontSize = 17.sp, lineHeight = 27.sp, modifier = Modifier.padding(vertical = 9.dp))
                Text(item.date, color = Muted, fontSize = 11.sp)
            }
        }
    }
}

@Composable private fun ReaderReflections(items: List<Reflection>) {
    if (items.isEmpty()) EmptyBookContent("这本书暂时没有个人想法")
    items.forEach { item ->
        Card(Modifier.fillMaxWidth().padding(top = 12.dp), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(16.dp)) {
                Text(item.chapter, color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                item.highlightText?.takeIf { it.isNotBlank() }?.let { Text("原文：$it", color = Muted, fontFamily = FontFamily.Serif, fontSize = 14.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 9.dp)) }
                Text(item.content, color = Ink, fontSize = 16.sp, lineHeight = 25.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 9.dp))
                Text(item.date, color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

@Composable private fun ReaderRelations(items: List<RelatedBookCard>, onOpen: (RelatedBookCard) -> Unit) {
    if (items.isEmpty()) EmptyBookContent("至少需要两本书，才能形成可浏览的关联")
    items.forEach { item ->
        Card(Modifier.fillMaxWidth().padding(top = 12.dp).clickable { onOpen(item) }, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BookCover(item.book, Modifier.width(48.dp).height(68.dp))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(if (item.relationType == "SHARED_TOPIC") "共同主题" else "互补阅读", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(item.book.title, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                Text(item.summary, color = Ink, fontSize = 14.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 12.dp))
                Text("关联观点", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                Text(item.commonPoints, color = Muted, fontSize = 12.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 5.dp))
                Text("不同可能性", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                Text(item.conflictingPoints, color = Muted, fontSize = 12.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 5.dp))
            }
        }
    }
}

@Composable private fun EmptyBookContent(text: String) { Text(text, color = Muted, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordScreen(onSave: (String, String, String) -> Unit) {
    var content by remember { mutableStateOf("") }; var source by remember { mutableStateOf("") }; var mood by remember { mutableStateOf("平静") }
    Page("此刻，你在想什么？", "快速记录", "写下一句话、一段感受，或书中打动你的内容。") {
        Text("思想正文", fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(top = 20.dp, bottom = 7.dp))
        OutlinedTextField(content, { content = it }, Modifier.fillMaxWidth().height(180.dp), placeholder = { Text("开始记录……") }, shape = RoundedCornerShape(16.dp))
        Text("来源（可选）", fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(top = 15.dp, bottom = 7.dp))
        OutlinedTextField(source, { source = it }, Modifier.fillMaxWidth(), placeholder = { Text("例如：《悉达多》第 67 页") }, shape = RoundedCornerShape(16.dp))
        Text("此刻的感受", fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(top = 15.dp, bottom = 7.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) { listOf("平静", "雀跃", "困惑", "坚定").forEach { item -> Text(item, Modifier.clickable { mood = item }.border(1.dp, if (mood == item) Gold else Color.LightGray, RoundedCornerShape(50)).background(if (mood == item) Color(0xFFF1E8D3) else Color.Transparent, RoundedCornerShape(50)).padding(horizontal = 11.dp, vertical = 8.dp), fontSize = 12.sp) } }
        Button(onClick = { onSave(content, source, mood); content = ""; source = "" }, enabled = content.isNotBlank(), modifier = Modifier.fillMaxWidth().padding(top = 18.dp), shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(containerColor = Ink)) { Text("保存到思想库", modifier = Modifier.padding(vertical = 4.dp)) }
    }
}

@Composable
private fun TimelineScreen(periods: List<TimelinePeriod>, darkLines: List<TimelineDarkLine>, darkLineNotice: String?, loading: Boolean, onRefresh: () -> Unit, viewpointCandidates: List<ViewpointCandidate>, viewpointConfirmed: List<ViewpointChangeEntity>, viewpointLoading: Boolean, onConfirmViewpoint: (ViewpointCandidate, String, String) -> Unit, onDismissViewpoint: (ViewpointCandidate) -> Unit) {
    var mode by rememberSaveable { mutableStateOf("总览") }

    Page(
        when (mode) { "总览" -> "翻阅你的月度长卷"; "观点演变" -> "一个问题，看见自己怎么变"; else -> "沿着五条暗线慢慢阅读自己" },
        "思想时间轴",
        when (mode) { "总览" -> "每个月一篇有标题的小传，主线与次要主题自然交融。"; "观点演变" -> "只有你确认过的变化才会成为演变节点。"; else -> "每条暗线都有自己的标题，并只在有证据的月份留下深度记录。" },
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 18.dp).background(Color(0xFFEFE9DC), RoundedCornerShape(16.dp)).padding(4.dp)) {
            listOf("总览大厅", "观点演变", "细流长廊").forEach { item ->
                Text(
                    item,
                    Modifier.weight(1f).clickable { mode = if (item == "总览大厅") "总览" else item }.background(if ((mode == "总览" && item == "总览大厅") || mode == item) Color.White else Color.Transparent, RoundedCornerShape(12.dp)).padding(vertical = 11.dp),
                    color = if ((mode == "总览" && item == "总览大厅") || mode == item) Ink else Muted,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }

        if (mode == "总览") {
            TimelineOverview(periods, loading, onRefresh)
        } else if (mode == "观点演变") {
            ViewpointEvolutionScreen(viewpointCandidates, viewpointConfirmed, viewpointLoading, onConfirmViewpoint, onDismissViewpoint)
        } else {
            DarkLineGallery(darkLines, darkLineNotice, loading, onRefresh)
        }
    }
}

@Composable
private fun ViewpointEvolutionScreen(candidates: List<ViewpointCandidate>, confirmed: List<ViewpointChangeEntity>, loading: Boolean, onConfirm: (ViewpointCandidate, String, String) -> Unit, onDismiss: (ViewpointCandidate) -> Unit) {
    if (loading) {
        Text("正在对照不同时期的表达…", color = Muted, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(top = 16.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        return
    }
    if (candidates.isEmpty() && confirmed.isEmpty()) {
        Card(Modifier.fillMaxWidth().padding(top = 18.dp), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(17.dp)) {
                Text("还没有可对照的观点", color = Ink, fontWeight = FontWeight.Bold)
                Text("同一主题在不同月份留下表达后，这里会把它们并排展示，由你确认是否真的发生了变化。", color = Muted, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 7.dp))
            }
        }
        return
    }
    if (candidates.isNotEmpty()) {
        Text("可能发生的变化", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 18.dp))
        Text("AI 只负责把两期表达并排；是否真的变了，由你判断。", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
    }
    candidates.forEach { candidate -> ViewpointCandidateCard(candidate, onConfirm, onDismiss) }
    if (confirmed.isNotEmpty()) {
        Text("你确认过的变化", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 22.dp))
    }
    confirmed.forEach { change -> ViewpointConfirmedCard(change) }
}

@Composable
private fun ViewpointCandidateCard(candidate: ViewpointCandidate, onConfirm: (ViewpointCandidate, String, String) -> Unit, onDismiss: (ViewpointCandidate) -> Unit) {
    var reason by rememberSaveable { mutableStateOf("") }
    var expanded by rememberSaveable { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().padding(top = 12.dp), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(16.dp)) {
            Text(candidate.topic, color = Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text("当时 · ${candidate.old.yearMonth}", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
            Text(candidate.old.content, color = Ink, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 4.dp))
            Text("最近 · ${candidate.new.yearMonth}", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
            Text(candidate.new.content, color = Ink, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 4.dp))
            Text("原始依据：${candidate.new.evidenceText.take(80)}${if (candidate.new.evidenceText.length > 80) "…" else ""}", color = Muted, fontSize = 11.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 8.dp))
            if (expanded) {
                OutlinedTextField(reason, { reason = it }, Modifier.fillMaxWidth().padding(top = 9.dp), placeholder = { Text("补充变化的原因（可选）") }, minLines = 1, maxLines = 3, shape = RoundedCornerShape(12.dp))
                Row(Modifier.fillMaxWidth().padding(top = 9.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf("深化" to ViewpointEvolutionPolicy.TYPE_DEEPENED, "动摇" to ViewpointEvolutionPolicy.TYPE_SHAKEN, "修正" to ViewpointEvolutionPolicy.TYPE_REVISED, "推翻" to ViewpointEvolutionPolicy.TYPE_OVERTURNED).forEach { (label, type) ->
                        Button(onClick = { onConfirm(candidate, type, reason); expanded = false; reason = "" }, shape = RoundedCornerShape(10.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 11.dp, vertical = 5.dp), colors = ButtonDefaults.buttonColors(containerColor = Ink)) { Text(label, fontSize = 12.sp) }
                    }
                    Button(onClick = { onDismiss(candidate); expanded = false; reason = "" }, shape = RoundedCornerShape(10.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 11.dp, vertical = 5.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEFE9DC))) { Text("不是变化", fontSize = 12.sp, color = Muted) }
                }
            } else {
                Text("这是否代表你的想法发生了变化？", color = Ink, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp).clickable { expanded = true })
            }
        }
    }
}

@Composable
private fun ViewpointConfirmedCard(change: ViewpointChangeEntity) {
    val label = when (change.changeType) {
        ViewpointEvolutionPolicy.TYPE_DEEPENED -> "深化"
        ViewpointEvolutionPolicy.TYPE_SHAKEN -> "动摇"
        ViewpointEvolutionPolicy.TYPE_REVISED -> "修正"
        ViewpointEvolutionPolicy.TYPE_OVERTURNED -> "推翻"
        else -> "不是变化"
    }
    Card(Modifier.fillMaxWidth().padding(top = 12.dp), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFF7F4EC))) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(change.topic, color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(label, color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Text("${change.oldYearMonth} → ${change.newYearMonth}", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 5.dp))
            if (change.reason.isNotBlank()) Text(change.reason, color = Ink, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 5.dp))
        }
    }
}

@Composable
internal fun TimelineOverview(periods: List<TimelinePeriod>, loading: Boolean, onRefresh: () -> Unit) {
    var expandedPeriodId by rememberSaveable { mutableStateOf<String?>(null) }
    Card(Modifier.fillMaxWidth().padding(top = 18.dp), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Ink)) {
        Column(Modifier.padding(18.dp)) {
            Text("总览大厅", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text("你的每个月，都是长卷中的一章。", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 27.sp, modifier = Modifier.padding(top = 8.dp))
            Text("小传只使用当月记录；点开后可以核对判断依据。", color = Color(0xFFCBD5DF), fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
    SectionTitle("月度小传")
    if (loading && periods.isEmpty()) {
        Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Gold) }
        Text("正在根据本地证据生成月度小传…", color = Muted, fontSize = 13.sp, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    } else if (periods.isEmpty()) {
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(19.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(18.dp)) {
                Text("还没有月度小传", color = Ink, fontWeight = FontWeight.Bold)
                Text("写下想法、读后感受或同步阅读记录后，AI 会按月份为你整理一篇谨慎的小传。", color = Muted, fontSize = 13.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 7.dp))
            }
        }
        Button(onClick = onRefresh, enabled = !loading, modifier = Modifier.fillMaxWidth().padding(top = 12.dp), shape = RoundedCornerShape(15.dp), colors = ButtonDefaults.buttonColors(containerColor = Ink)) { Text("生成我的月度长卷") }
    } else {
        periods.forEachIndexed { index, period ->
            OverviewPeriodCard(
                period = period,
                previous = periods.getOrNull(index - 1),
                current = index == periods.lastIndex,
                expanded = expandedPeriodId == period.id,
                onToggle = { expandedPeriodId = if (expandedPeriodId == period.id) null else period.id },
            )
        }
        Button(onClick = onRefresh, enabled = !loading, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp), colors = ButtonDefaults.buttonColors(containerColor = Ink)) { if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White) else Text("重新生成月度长卷") }
    }
}

@Composable
private fun OverviewPeriodCard(period: TimelinePeriod, previous: TimelinePeriod?, current: Boolean, expanded: Boolean, onToggle: () -> Unit) {
    val date = formatYearMonth(period.yearMonth.ifBlank { period.startDate.take(7) })
    val reasons = TimelineNarratives.reasons(period)
    Row(Modifier.fillMaxWidth().padding(bottom = 13.dp).height(IntrinsicSize.Min)) {
        Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(14.dp).background(if (current) Gold else Color(0xFFBBC2C8), CircleShape))
            Box(Modifier.width(2.dp).weight(1f).background(Color(0xFFE2DED5)))
        }
        Card(Modifier.weight(1f).padding(start = 12.dp).clickable(onClick = onToggle), shape = RoundedCornerShape(19.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(16.dp)) {
                Text(if (date.isBlank()) "月度记录" else date, color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(period.title, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 5.dp))
                val coreTopic = period.coreTopic.ifBlank { period.topics.firstOrNull().orEmpty() }
                if (coreTopic.isNotBlank()) Text("主线 · $coreTopic", color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                if (period.secondaryTopics.isNotEmpty()) Text("次要 · ${period.secondaryTopics.joinToString(" · ")}", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp))
                Text(TimelineNarratives.periodNarrative(period), color = Muted, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 7.dp))
                Text(monthEvidenceLabel(period), color = if (period.evidenceQuality == "LOW") Gold else Color(0xFF2E7D58), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 9.dp))
                if (current) Text("本月 · 持续更新", color = Color(0xFF2E7D58), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 5.dp))
                Text(if (expanded) "收起本月依据  ↑" else "查看本月依据  ↓", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 11.dp))
                if (expanded) {
                    Text("与上一个有记录的月份相比", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
                    Text(TimelineNarratives.transition(period, previous), color = Muted, fontSize = 12.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 5.dp))
                    Text("为什么这样判断", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 15.dp))
                    if (reasons.isEmpty()) Text("当前月份只有概括性说明；同步更多记录后，原因会更完整。", color = Muted, fontSize = 12.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 5.dp))
                    reasons.take(5).forEach { finding ->
                        TimelineReason(finding.content, TimelineNarratives.reasonNote(finding))
                    }
                }
            }
        }
    }
}

internal fun formatYearMonth(value: String): String = runCatching {
    val month = YearMonth.parse(value)
    "${month.year} 年 ${month.monthValue} 月"
}.getOrDefault(value)

internal fun monthEvidenceLabel(period: TimelinePeriod): String = when (period.evidenceQuality) {
    "HIGH" -> "${period.evidenceCount} 条有效记录 · 证据较丰富"
    "MEDIUM" -> "${period.evidenceCount} 条有效记录 · 证据正在丰富"
    "LOW" -> "${period.evidenceCount} 条有效记录 · 谨慎版小传"
    else -> if (period.evidenceCount > 0) "${period.evidenceCount} 条有效记录" else "旧版时间记录"
}

@Composable
internal fun DarkLineGallery(lines: List<TimelineDarkLine>, notice: String? = null, loading: Boolean = false, onRefresh: () -> Unit = {}) {
    var selectedLineId by rememberSaveable { mutableStateOf("") }
    var selectionWasManual by rememberSaveable { mutableStateOf(false) }
    var expandedEntryId by rememberSaveable(selectedLineId) { mutableStateOf<String?>(null) }
    val firstPopulatedLine = lines.firstOrNull { it.entries.isNotEmpty() }
    val selectedLine = lines.firstOrNull { it.id == selectedLineId }
        ?: firstPopulatedLine
        ?: lines.firstOrNull()

    LaunchedEffect(lines, selectionWasManual) {
        if (!selectionWasManual) {
            selectedLineId = firstPopulatedLine?.id ?: selectedLineId.ifBlank { "SELF_DIRECTION" }
        }
    }

    Card(Modifier.fillMaxWidth().padding(top = 18.dp), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Ink)) {
        Column(Modifier.padding(18.dp)) {
            Text("细流长廊", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text("五条暗线，各自拥有一间阅览室。", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 27.sp, modifier = Modifier.padding(top = 8.dp))
            Text("同一条记录可以照亮多条暗线，但每条线都必须给出自己的解释和依据。", color = Color(0xFFCBD5DF), fontSize = 12.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
    if (notice != null) {
        Card(Modifier.fillMaxWidth().padding(top = 12.dp), shape = RoundedCornerShape(17.dp), colors = CardDefaults.cardColors(containerColor = SoftCoral)) {
            Column(Modifier.padding(15.dp)) {
                Text("暗线生成状态", color = Ink, fontWeight = FontWeight.Bold)
                Text(notice, color = Muted, fontSize = 12.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 6.dp))
                Button(onClick = onRefresh, enabled = !loading, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = Ink)) {
                    if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White) else Text("重新生成细流长廊")
                }
            }
        }
    }
    SectionTitle("选择一条暗线")
    lines.forEach { line ->
        val selected = line.id == selectedLine?.id
        Card(
            Modifier.fillMaxWidth().padding(bottom = 9.dp).clickable {
                selectionWasManual = true
                selectedLineId = line.id
            },
            shape = RoundedCornerShape(17.dp),
            colors = CardDefaults.cardColors(containerColor = if (selected) Ink else Color.White),
        ) {
            Column(Modifier.padding(15.dp)) {
                Text(line.title, color = if (selected) Gold else Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(line.path, color = if (selected) Color.White else Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                Text("${line.entries.size} 个有记录月份", color = if (selected) Color(0xFFCBD5DF) else Gold, fontSize = 10.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }

    selectedLine?.let { line ->
        val otherPopulatedLine = lines.firstOrNull { it.id != line.id && it.entries.isNotEmpty() }
        SectionTitle("${line.title} · 独立阅览室")
        Text(line.description, color = Muted, fontSize = 13.sp, lineHeight = 21.sp, modifier = Modifier.padding(bottom = 13.dp))
        if (line.entries.isEmpty()) {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.padding(17.dp)) {
                    Text("这条暗线还没有足够证据", color = Ink, fontWeight = FontWeight.Bold)
                    Text(
                        if (otherPopulatedLine == null) "五条暗线目前都没有形成可验证的月度记录。长廊不会为了填满月份而编造内容。"
                        else "只有当前的“${line.title}”还没有记录；“${otherPopulatedLine.title}”等暗线已经有可阅读的月份。",
                        color = Muted,
                        fontSize = 12.sp,
                        lineHeight = 19.sp,
                        modifier = Modifier.padding(top = 7.dp),
                    )
                    if (otherPopulatedLine != null) {
                        Button(
                            onClick = {
                                selectionWasManual = true
                                selectedLineId = otherPopulatedLine.id
                            },
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Ink),
                        ) {
                            Text("查看已有记录：${otherPopulatedLine.title}")
                        }
                    }
                }
            }
        } else {
            line.entries.forEachIndexed { index, entry ->
                DarkLineEntryCard(
                    entry = entry,
                    current = index == line.entries.lastIndex,
                    expanded = expandedEntryId == entry.id,
                    onToggle = { expandedEntryId = if (expandedEntryId == entry.id) null else entry.id },
                )
            }
        }
    }
}

@Composable
private fun DarkLineEntryCard(entry: TimelineDarkLineEntry, current: Boolean, expanded: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 13.dp).height(IntrinsicSize.Min)) {
        Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(14.dp).background(if (current) Gold else Color(0xFFBBC2C8), CircleShape))
            Box(Modifier.width(2.dp).weight(1f).background(Color(0xFFE2DED5)))
        }
        Card(Modifier.weight(1f).padding(start = 12.dp).clickable(onClick = onToggle), shape = RoundedCornerShape(19.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(16.dp)) {
                Text(formatYearMonth(entry.yearMonth), color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(entry.title, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 5.dp))
                Text(entry.narrative, color = Muted, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 7.dp))
                Text(darkLineEvidenceLabel(entry), color = if (entry.evidenceQuality == "LOW") Gold else Color(0xFF2E7D58), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 9.dp))
                Text(if (expanded) "收起暗线依据  ↑" else "查看暗线依据  ↓", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 11.dp))
                if (expanded) {
                    Text("沿着这条暗线发生了什么", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
                    Text(entry.changeFromPrevious, color = Muted, fontSize = 12.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 5.dp))
                    Text("为什么这样判断", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 15.dp))
                    entry.findings.take(4).forEach { finding ->
                        TimelineReason(finding.content, darkLineReasonNote(finding))
                    }
                }
            }
        }
    }
}

internal fun darkLineEvidenceLabel(entry: TimelineDarkLineEntry): String = when (entry.evidenceQuality) {
    "HIGH" -> "${entry.evidenceCount} 条暗线依据 · 较丰富"
    "MEDIUM" -> "${entry.evidenceCount} 条暗线依据 · 正在丰富"
    else -> "${entry.evidenceCount} 条暗线依据 · 谨慎记录"
}

internal fun darkLineReasonNote(finding: TimelineDarkLineFinding): String = when (finding.layer) {
    "INFERENCE" -> "这是这条暗线基于现有记录形成的谨慎解释，不是对你的定论。"
    else -> finding.evidence.firstOrNull()?.let { listOf(it.date, it.source).filter(String::isNotBlank).joinToString(" · ") }
        .orEmpty().ifBlank { "来自这个月份留下的原始记录。" }
}

@Composable
internal fun TopicTimelineAnalysis(selectedTopics: Set<String>, periods: List<TimelinePeriod>) {
    SectionTitle(selectedTopics.joinToString(" × ") + " · 逐月分析")
    val matched = periods.filter { period -> period.topics.any { it in selectedTopics } || period.findings.any { it.topic in selectedTopics } }
    var expandedPeriodId by rememberSaveable(selectedTopics.joinToString("|")) { mutableStateOf<String?>(null) }
    if (matched.isEmpty()) {
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(19.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Text("当前时间轴中还没有足够证据支持这些主题。你可以选择其他主题，或在同步新记录后重新生成。", color = Muted, fontSize = 13.sp, lineHeight = 21.sp, modifier = Modifier.padding(17.dp))
        }
        return
    }
    TimelineNarratives.topicStory(selectedTopics, matched)?.let { story ->
        Card(Modifier.fillMaxWidth().padding(bottom = 14.dp), shape = RoundedCornerShape(21.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFF1E8D3))) {
            Column(Modifier.padding(17.dp)) {
                Text(story.dateRange, color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(story.title, color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 7.dp))
                Text(story.overview, color = Muted, fontSize = 13.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
    matched.forEach { period ->
        val expanded = expandedPeriodId == period.id
        Card(
            Modifier.fillMaxWidth().padding(bottom = 10.dp).clickable { expandedPeriodId = if (expanded) null else period.id },
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("${period.startDate} — ${period.endDate}", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(period.title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 5.dp))
                Text(TimelineNarratives.periodNarrative(period), color = Muted, fontSize = 12.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 7.dp))
                Text(if (expanded) "收起原因  ↑" else "查看本月变化的原因  ↓", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                if (expanded) {
                    val reasons = TimelineNarratives.reasons(period, selectedTopics)
                    if (reasons.isEmpty()) Text("现有记录还不足以给出更具体的原因。", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
                    reasons.take(6).forEach { finding -> TimelineReason(finding.content, TimelineNarratives.reasonNote(finding)) }
                }
            }
        }
    }
}

@Composable
private fun TimelineReason(content: String, note: String) {
    Column(Modifier.fillMaxWidth().padding(top = 9.dp).background(SoftBlue, RoundedCornerShape(13.dp)).padding(12.dp)) {
        Text(content, color = Ink, fontSize = 13.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
        Text(note, color = Muted, fontSize = 10.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 5.dp))
    }
}

internal fun bookMentionPrefix(title: String): String = title.trim().takeIf(String::isNotBlank)?.let { "@《$it》 " }.orEmpty()

internal fun bookContextDraft(title: String?, currentDraft: String): String {
    val prefix = title?.let(::bookMentionPrefix).orEmpty()
    val question = currentDraft.replace(Regex("^@《[^》]+》\\s*"), "")
    return if (prefix.isBlank()) question else prefix + question
}

@Composable private fun AiScreen(embeddedCount: Int, messages: List<ChatMessage>, pendingMessage: String?, answer: String?, uncertainty: String?, answerMode: String, error: String?, answering: Boolean, activeToolName: String?, hasTrace: Boolean, modelName: String, contextBook: Book?, onClearContext: () -> Unit, onSearch: (String) -> Unit, onEndConversation: () -> Unit, onCitationClick: (String) -> Unit, onOpenTrace: () -> Unit, personalizationReady: Boolean = true, hasWeReadKey: Boolean = false, hasAiKey: Boolean = false, isSyncing: Boolean = false, timelineLoading: Boolean = false, onSyncWeRead: () -> Unit = {}, onGenerateTimeline: () -> Unit = {}, onOpenSettings: () -> Unit = {}) {
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(contextBook?.id) { query = bookContextDraft(contextBook?.title, query) }
    val mentionPrefix = contextBook?.title?.let(::bookMentionPrefix).orEmpty()
    val hasQuestionText = query.removePrefix(mentionPrefix).isNotBlank()
    Page("和 $modelName 聊聊", "AI 对话", "它会结合你的本地检索结果、长期画像和近期对话回答。检索过程放在独立页面。") {
        if (!personalizationReady) PersonalizationReadinessCard(hasWeReadKey, hasAiKey, isSyncing, timelineLoading, onSyncWeRead, onGenerateTimeline, onOpenSettings)
        contextBook?.let { book ->
            Row(Modifier.fillMaxWidth().padding(top = 16.dp).background(Color(0xFFF1E8D3), RoundedCornerShape(14.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("当前书籍：《${book.title}》", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("取消", color = Gold, fontSize = 11.sp, modifier = Modifier.clickable { query = bookContextDraft(null, query); onClearContext() })
            }
        }
        if (messages.isEmpty() && pendingMessage == null) {
            Card(Modifier.fillMaxWidth().padding(top = 18.dp), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.padding(17.dp)) {
                    Text("可以连续追问", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("例如：我最近关注的主题发生了什么变化？", color = Ink, fontSize = 16.sp, lineHeight = 24.sp, modifier = Modifier.padding(top = 7.dp))
                }
            }
        }
        messages.takeLast(20).forEach { ChatBubble(it.role, it.content, it.date, it.citations, onCitationClick, it.keyPoints, it.counterEvidence, it.uncertainty, it.responseMode) }
        pendingMessage?.let { ChatBubble("USER", it, "正在发送") }
        if (answering) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Gold)
                Text(activeToolName?.let { "正在调用本地工具：$it…" } ?: "正在本地检索并等待 $modelName…", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 9.dp))
            }
        }
        if (!answering && answer != null && messages.lastOrNull()?.content != answer) ChatBubble("ASSISTANT", answer, "刚刚", uncertainty = uncertainty, responseMode = answerMode)
        error?.let {
            Card(Modifier.fillMaxWidth().padding(top = 12.dp), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFFFE9E7))) {
                Column(Modifier.padding(14.dp)) {
                    Text("本次回答没有完成", color = Color(0xFF9B3F3F), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(it, color = Ink, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 5.dp))
                }
            }
        }
        if (hasTrace) Text("查看本次工具与检索过程  →", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 17.dp).clickable { onOpenTrace() })
        if (messages.isNotEmpty()) Text("结束本轮并沉淀到知识库  →", color = Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 13.dp).clickable { onEndConversation() })
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(top = 18.dp), placeholder = { Text("输入消息，继续追问…") }, minLines = 2, maxLines = 5, shape = RoundedCornerShape(17.dp))
        Button(onClick = { val value = query.trim(); query = mentionPrefix; onSearch(value) }, enabled = hasQuestionText && !answering, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), shape = RoundedCornerShape(15.dp), colors = ButtonDefaults.buttonColors(containerColor = Ink)) { Text(if (answering) "正在回答" else "发送") }
    }
}

@Composable
private fun PersonalizationReadinessCard(hasWeReadKey: Boolean, hasAiKey: Boolean, isSyncing: Boolean, timelineLoading: Boolean, onSyncWeRead: () -> Unit, onGenerateTimeline: () -> Unit, onOpenSettings: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(top = 16.dp), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFF1E8D3))) {
        Column(Modifier.padding(16.dp)) {
            Text("先让图书馆认识你", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text("个性化回答需要两步准备。完成后再问一次试试。", color = Ink, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 5.dp))
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("① 同步微信读书", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(if (hasWeReadKey) "导入书架、划线和想法" else "先在设置中连接微信读书", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp))
                }
                Button(onClick = { if (hasWeReadKey) onSyncWeRead() else onOpenSettings() }, enabled = !isSyncing, shape = RoundedCornerShape(11.dp), colors = ButtonDefaults.buttonColors(containerColor = Ink)) { Text(if (isSyncing) "同步中…" else if (hasWeReadKey) "同步" else "去设置", fontSize = 12.sp) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("② 生成思想时间轴", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(if (hasAiKey) "AI 会按月份整理一篇谨慎的小传" else "需要先在设置中填写 AI Key", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp))
                }
                Button(onClick = { if (hasAiKey) onGenerateTimeline() else onOpenSettings() }, enabled = !timelineLoading, shape = RoundedCornerShape(11.dp), colors = ButtonDefaults.buttonColors(containerColor = Ink)) { Text(if (timelineLoading) "生成中…" else "生成", fontSize = 12.sp) }
            }
        }
    }
}

@Composable
private fun ChatBubble(role: String, content: String, meta: String, citations: List<CitationCard> = emptyList(), onCitationClick: (String) -> Unit = {}, keyPoints: List<AnswerSectionCard> = emptyList(), counterEvidence: List<AnswerSectionCard> = emptyList(), uncertainty: String? = null, responseMode: String = "DIRECT") {
    val user = role == "USER"
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = if (user) Arrangement.End else Arrangement.Start) {
        Card(Modifier.fillMaxWidth(0.86f), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = if (user) Ink else Color.White)) {
            Column(Modifier.padding(14.dp)) {
                Text(if (user) "你" else "AI 回答", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(content, color = if (user) Color.White else Ink, fontSize = 15.sp, lineHeight = 23.sp, modifier = Modifier.padding(top = 5.dp))
                Text(meta, color = if (user) Color(0xFFCBD5DF) else Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 7.dp))
                if (!user && keyPoints.isNotEmpty()) {
                    Text("关键判断", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
                    keyPoints.forEachIndexed { index, point ->
                        Text("${index + 1}. ${point.statement}", color = Ink, fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 9.dp))
                        point.citations.forEach { CitationCardView(it, onCitationClick) }
                    }
                }
                if (!user && counterEvidence.isNotEmpty()) {
                    Text("不同可能性与反例", color = Color(0xFF9B6C2E), fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
                    counterEvidence.forEach { point ->
                        Text(point.statement, color = Ink, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 7.dp))
                        point.citations.forEach { CitationCardView(it, onCitationClick) }
                    }
                }
                if (!user && keyPoints.isEmpty() && citations.isNotEmpty()) {
                    Text("依据", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                    citations.forEach { CitationCardView(it, onCitationClick) }
                }
                if (!user && uncertainty != null && responseMode in setOf("GROUNDED", "ANALYTICAL")) Text(uncertaintyLabel(uncertainty), color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 12.dp))
            }
        }
    }
}

@Composable
private fun CitationCardView(citation: CitationCard, onCitationClick: (String) -> Unit) {
    Card(Modifier.fillMaxWidth().padding(top = 7.dp).clickable { onCitationClick(citation.citationId) }, shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFF5F3EE))) {
        Column(Modifier.padding(11.dp)) {
            Text(citation.source, color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(citation.excerpt, color = Ink, fontSize = 12.sp, lineHeight = 18.sp, maxLines = 3, modifier = Modifier.padding(top = 4.dp))
            if (citation.reason.isNotBlank()) Text(citation.reason, color = Muted, fontSize = 10.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 5.dp))
        }
    }
}

@Composable
private fun CitationDetailScreen(detail: com.xinchen.personallibrary.data.CitationDetail?, loading: Boolean, onBack: () -> Unit) = Page("本地证据详情", "引用依据", "引用内容完全来自手机本地数据库；AI 不能修改这里的原始证据。") {
    Text("← 返回对话", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 17.dp).clickable { onBack() })
    if (loading) {
        Row(Modifier.fillMaxWidth().padding(top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Gold)
            Text("正在读取本地证据…", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(start = 10.dp))
        }
    } else if (detail == null) {
        Text("没有找到这条证据。", color = Muted, modifier = Modifier.padding(top = 24.dp))
    } else {
        Card(Modifier.fillMaxWidth().padding(top = 16.dp), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Ink)) {
            Column(Modifier.padding(17.dp)) {
                Text(when (detail.kind) { "PROFILE" -> "长期画像"; "COGNITIVE" -> "认知结论"; else -> "原始证据" }, color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(detail.title, color = Color.White, fontSize = 17.sp, lineHeight = 25.sp, modifier = Modifier.padding(top = 7.dp))
                if (detail.reason.isNotBlank()) Text("引用原因：${detail.reason}", color = Color(0xFFCBD5DF), fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 9.dp))
                if (detail.isSnapshotFallback) Text("原片段已变化，当前显示回答生成时保存的本地快照。", color = Color(0xFFFFD98A), fontSize = 11.sp, modifier = Modifier.padding(top = 9.dp))
            }
        }
        SectionTitle(if (detail.evidence.size > 1) "支持证据 · ${detail.evidence.size} 条" else "原始内容")
        detail.evidence.forEach { item ->
            Card(Modifier.fillMaxWidth().padding(bottom = 10.dp), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.padding(15.dp)) {
                    Text(item.source, color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    if (item.date.isNotBlank()) Text(item.date, color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 3.dp))
                    Text(item.content, color = Ink, fontSize = 15.sp, lineHeight = 23.sp, modifier = Modifier.padding(top = 8.dp))
                    if (item.sourceType == "highlight") Text("书中陈述，不代表你认同", color = Color(0xFF9B6C2E), fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun RetrievalTraceScreen(query: String, agentSteps: List<AgentStepTrace>, tools: List<ToolTrace>, trace: List<RetrievalTrace>, evidenceCount: Int, profileCount: Int, messageCount: Int, modelName: String, onBack: () -> Unit) = Page("本次任务是怎样工作的", "工具与检索过程", "这里展示 Planner 的动作决策、工具 Observation、语义召回以及实际发送给模型的内容。") {
    Text("← 返回对话", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 17.dp).clickable { onBack() })
    Card(Modifier.fillMaxWidth().padding(top = 14.dp), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Ink)) {
        Column(Modifier.padding(17.dp)) {
            Text("用户问题", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(query.ifBlank { "尚未进行检索" }, color = Color.White, fontSize = 17.sp, lineHeight = 25.sp, modifier = Modifier.padding(top = 7.dp))
            Text(when { trace.isNotEmpty() -> "发送给 $modelName：$evidenceCount 条相关证据 · $profileCount 条长期画像 · $messageCount 条近期对话"; agentSteps.isNotEmpty() -> "由 $modelName 动态选择下一步，最多执行 3 次只读工具"; else -> "本次由本地规则或工具直接回答" }, color = Color(0xFFCBD5DF), fontSize = 11.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 9.dp))
        }
    }
    if (agentSteps.isNotEmpty()) {
        SectionTitle("Planner 决策 · ${agentSteps.size} 步")
        agentSteps.forEach { item ->
            Card(Modifier.fillMaxWidth().padding(bottom = 10.dp), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = SoftPurple)) {
                Column(Modifier.padding(15.dp)) {
                    Text("第 ${item.step} 步 · ${agentActionLabel(item.action)}", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    if (!item.toolId.isNullOrBlank()) Text("工具：${item.toolId}", color = Gold, fontSize = 11.sp, modifier = Modifier.padding(top = 5.dp))
                    Text(item.reason, color = Muted, fontSize = 11.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
    if (tools.isNotEmpty()) {
        SectionTitle("执行工具 · ${tools.size} 个")
        tools.forEachIndexed { index, item ->
            Card(Modifier.fillMaxWidth().padding(bottom = 10.dp), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = if (item.succeeded) SoftBlue else SoftCoral)) {
                Column(Modifier.padding(15.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${index + 1}. ${item.name}", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(if (item.succeeded) "已完成 · ${item.durationMs}ms" else "执行失败", color = if (item.succeeded) Color(0xFF2E7D58) else Color(0xFF9B3F3F), fontSize = 10.sp)
                    }
                    Text(item.reason, color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                    Text(item.resultSummary, color = Ink, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
    if (trace.isNotEmpty()) SectionTitle("本地语义召回 · ${trace.size} 条候选")
    trace.forEachIndexed { index, item ->
        Card(Modifier.fillMaxWidth().padding(bottom = 10.dp), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = if (item.sentToAi) Color.White else Color(0xFFF1EFEA))) {
            Column(Modifier.padding(15.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("#${index + 1}  ${retrievalLayer(item)}", color = if (item.sentToAi) Gold else Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(if (item.sentToAi) "已发送" else "仅候选", color = if (item.sentToAi) Color(0xFF2E7D58) else Muted, fontSize = 11.sp)
                }
                Text(item.content, color = Ink, fontSize = 14.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 8.dp))
                if (item.source.isNotBlank()) Text(item.source, color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 6.dp))
                LinearProgressIndicator(progress = { item.score.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(top = 9.dp), color = if (item.sentToAi) Gold else Color(0xFFBBC2C8), trackColor = Color(0xFFE9E5DC))
                Text("余弦相似度 ${(item.score * 100).toInt()}%", color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

private fun agentActionLabel(action: String): String = when (action) {
    "CALL_TOOL" -> "调用工具"
    "USE_PERSONAL_RAG" -> "检索个人知识"
    "ANSWER_GENERAL" -> "通用模型回答"
    "ANSWER_FROM_TOOLS" -> "根据工具结果回答"
    "REFUSE" -> "安全拒绝"
    else -> action
}

private fun retrievalLayer(item: RetrievalTrace): String = when (item.ownerType) {
    "PROFILE" -> "长期画像"
    "EVIDENCE" -> "原始证据"
    else -> when (item.layer) { "FACT" -> "事实层"; "OPINION" -> "观点层"; "INFERENCE" -> "推理层"; else -> item.layer }
}

private fun uncertaintyLabel(value: String?): String = "不确定性：" + when (value) { "LOW" -> "低"; "MEDIUM" -> "中"; else -> "高" }

@Composable
private fun ProfileScreen(profiles: List<ProfileCard>, onOpen: (ProfileCard) -> Unit, displayName: String = "新晨") = Page("系统如何认识你", "长期画像", "画像来自你的真实记录；每一条都可以核对、确认或纠正。") {
    val narrative = profiles.firstOrNull { it.layer == "NARRATIVE" && it.status != "REJECTED" }
    val facts = profiles.filter { it.layer == "FACT" }
    val opinions = profiles.filter { it.layer == "OPINION" }
    if (narrative == null) {
        Card(Modifier.fillMaxWidth().padding(top = 16.dp), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(20.dp)) {
                Text("画像还在形成中", color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("生成或重新生成时间轴时，系统会根据你的明确表达创建画像。已有的记录越多，画像越准确。", color = Muted, fontSize = 13.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
    narrative?.let { profile ->
        Card(Modifier.fillMaxWidth().padding(top = 14.dp), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Ink)) {
            Column(Modifier.padding(20.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("你的成长画像", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("更新于 ${profile.updatedAt}", color = Color(0xFF8FA3B8), fontSize = 10.sp)
                }
                profileStatementParagraphs(profile.statement, displayName).forEachIndexed { index, paragraph ->
                    Row(Modifier.fillMaxWidth().padding(top = if (index == 0) 14.dp else 11.dp)) {
                        Box(Modifier.padding(top = 9.dp).size(5.dp).background(Gold, androidx.compose.foundation.shape.CircleShape))
                        Text(paragraph, color = Color.White, fontSize = 14.5.sp, lineHeight = 25.sp, modifier = Modifier.padding(start = 11.dp))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 16.dp).background(Color(0xFF3B4E6B), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("事实 ${facts.size} 条", color = Color(0xFFCBD5DF), fontSize = 11.sp)
                    Text("·", color = Color(0xFF8FA3B8), fontSize = 11.sp)
                    Text("观点 ${opinions.size} 条", color = Color(0xFFCBD5DF), fontSize = 11.sp)
                    Text("·", color = Color(0xFF8FA3B8), fontSize = 11.sp)
                    Text("点击下方依据可核对", color = Color(0xFFCBD5DF), fontSize = 11.sp)
                }
            }
        }
    }
    fun label(profile: ProfileCard) = if (profile.layer == "FACT") "事实依据" else "观点与偏好"
    @Composable fun EvidenceGroup(title: String, items: List<ProfileCard>, accent: Color) {
        if (items.isEmpty()) return
        SectionTitle(title)
        items.forEach { profile ->
            val statusColor = when (profile.status) { "CONFIRMED" -> Color(0xFF2E7D58); "REJECTED" -> Color(0xFF9B3F3F); else -> Color(0xFFB07A1F) }
            Card(Modifier.fillMaxWidth().padding(top = 12.dp).clickable { onOpen(profile) }, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Row {
                    Box(Modifier.width(4.dp).height(84.dp).background(accent.copy(alpha = .55f)))
                    Column(Modifier.padding(15.dp).weight(1f)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(label(profile), color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(6.dp).background(statusColor, androidx.compose.foundation.shape.CircleShape))
                                Text(profileStatus(profile.status), color = statusColor, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 5.dp))
                            }
                        }
                        Text(profile.statement.replace("该用户", displayName).replace("用户", displayName), color = Ink, fontSize = 15.sp, lineHeight = 23.sp, modifier = Modifier.padding(top = 7.dp))
                        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).height(4.dp).background(Color(0xFFEDEAE2), RoundedCornerShape(2.dp))) {
                                Box(Modifier.fillMaxWidth(profile.confidence.coerceIn(.05f, 1f)).height(4.dp).background(Ink.copy(alpha = .45f), RoundedCornerShape(2.dp)))
                            }
                            Text("把握 ${(profile.confidence * 100).toInt()}%", color = Muted, fontSize = 10.sp, modifier = Modifier.padding(start = 8.dp))
                            Text("依据 →", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp))
                        }
                    }
                }
            }
        }
    }
    EvidenceGroup("事实依据 · ${facts.size}", facts, SoftBlue)
    EvidenceGroup("观点与偏好 · ${opinions.size}", opinions, Color(0xFFD9A441))
}

/** 综合画像分段：按句切分并合并成 3~5 个可读段落；称呼从“该用户/用户”换成显示名。 */
internal fun profileStatementParagraphs(statement: String, displayName: String): List<String> {
    val personalized = statement.replace("该用户", displayName).replace("用户", displayName)
    val sentences = personalized.split('。').map(String::trim).filter(String::isNotEmpty).map { if (it.endsWith("。")) it else "$it。" }
    if (sentences.size <= 5) return sentences
    val perGroup = sentences.size / 5 + 1
    return sentences.chunked(perGroup).map { it.joinToString("") }
}

@Composable
private fun ProfileDetailScreen(detail: ProfileDetailCard?, loading: Boolean, onConfirm: (String) -> Unit, onReject: (String) -> Unit, onDelete: (String) -> Unit, onBack: () -> Unit) = Page("画像详情", "长期画像", "画像不是不可更改的标签，你始终拥有确认、否认和删除权。") {
    Text("← 返回画像", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 17.dp).clickable { onBack() })
    if (loading) CircularProgressIndicator(Modifier.padding(top = 24.dp), color = Gold)
    else detail?.let { item ->
        Card(Modifier.fillMaxWidth().padding(top = 15.dp), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Ink)) {
            Column(Modifier.padding(17.dp)) {
                Text(profileStatus(item.profile.status), color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(item.profile.statement.replace("该用户", "你").replace("用户", "你"), color = Color.White, fontSize = 18.sp, lineHeight = 27.sp, modifier = Modifier.padding(top = 8.dp))
                Text("置信度 ${(item.profile.confidence * 100).toInt()}%", color = Color(0xFFCBD5DF), fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
        Text("这条画像准确吗？你的判断会直接影响它参与回答的程度。", color = Muted, fontSize = 12.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 12.dp))
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ onConfirm(item.profile.id) }, Modifier.weight(1f), shape = RoundedCornerShape(13.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D58))) { Text("确认", fontWeight = FontWeight.Bold) }
            Button({ onReject(item.profile.id) }, Modifier.weight(1f), shape = RoundedCornerShape(13.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF3EFE5))) { Text("不符合", color = Color(0xFF9B6C2E), fontWeight = FontWeight.Bold) }
            Button({ onDelete(item.profile.id) }, Modifier.weight(1f), shape = RoundedCornerShape(13.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF9ECEA))) { Text("删除", color = Color(0xFF9B3F3F), fontWeight = FontWeight.Bold) }
        }
        SectionTitle("形成依据 · ${item.evidence.size} 条")
        if (item.evidence.isEmpty()) Text("这条画像目前没有可读取的原始依据，建议拒绝或删除。", color = Color(0xFF9B6C2E), fontSize = 13.sp)
        item.evidence.forEachIndexed { index, evidence ->
            Card(Modifier.fillMaxWidth().padding(bottom = 10.dp), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFFCFBF7))) {
                Column(Modifier.padding(14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("依据 ${index + 1} · ${evidence.source}", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        if (evidence.date.isNotBlank()) Text(evidence.date, color = Muted, fontSize = 10.sp)
                    }
                    Text(evidence.content, color = Ink, fontSize = 14.sp, lineHeight = 23.sp, modifier = Modifier.padding(top = 7.dp))
                }
            }
        }
        Unit
    } ?: if (!loading) Text("没有找到这条画像。", color = Muted, modifier = Modifier.padding(top = 22.dp)) else Unit
}

private fun profileStatus(status: String): String = when (status) { "CONFIRMED" -> "已确认"; "REJECTED" -> "已拒绝"; "SUPERSEDED" -> "已被新信息取代"; "EXPIRED" -> "可能已过时"; else -> "等待确认" }

@Composable internal fun SettingsScreen(connected: Boolean, hasAiApiKey: Boolean, syncing: Boolean, selectedModelId: String, displayName: String, onSaveDisplayName: (String) -> Unit, onSelectModel: (String) -> Unit, onSaveAiProviderKey: (String) -> Unit, onClearAiProviderKey: () -> Unit, onConnect: (String) -> Unit, onSync: () -> Unit, onDisconnect: () -> Unit, onOpenProfile: () -> Unit) {
    var key by remember { mutableStateOf("") }
    var aiKey by remember(selectedModelId) { mutableStateOf("") }
    Page("数据与连接", "设置", "你的密钥只在本机加密保存，Git 和界面日志都不会记录。") {
        SectionTitle("个人称呼")
        DisplayNameSettingsCard(displayName, onSaveDisplayName)
        SectionTitle("长期画像")
        Card(Modifier.fillMaxWidth().clickable { onOpenProfile() }, shape = RoundedCornerShape(19.dp), colors = CardDefaults.cardColors(containerColor = Ink)) {
            Column(Modifier.padding(16.dp)) {
                Text("查看系统如何认识你", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("查看每条画像的证据，并确认、不符合或删除。", color = Color.White, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
        SectionTitle("AI 模型")
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(19.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(16.dp)) {
                var modelListExpanded by rememberSaveable { mutableStateOf(false) }
                val visibleModels = if (modelListExpanded) AiModels.all else AiModels.all.filter { it.id == selectedModelId }
                visibleModels.forEach { model ->
                    val selected = model.id == selectedModelId
                    Card(Modifier.fillMaxWidth().padding(bottom = 8.dp).clickable { onSelectModel(model.id) }, shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = if (selected) Color(0xFFFFF4DA) else Color(0xFFF5F3EE))) {
                        Row(Modifier.fillMaxWidth().padding(13.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column { Text(model.displayName, color = Ink, fontWeight = FontWeight.Bold); Text(model.modelName, color = Muted, fontSize = 11.sp) }
                            Text(if (selected) "已选择" else "选择", color = if (selected) Gold else Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Text(if (modelListExpanded) "收起模型列表 ▴" else "切换其他模型 ▾（共 ${AiModels.all.size} 个）", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp).clickable { modelListExpanded = !modelListExpanded })
            }
        }
        SectionTitle("AI 直连")
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(19.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(16.dp)) {
                val model = AiModels.find(selectedModelId)
                Text(if (hasAiApiKey) "${model.displayName} 已配置" else "尚未配置 ${model.displayName}", color = if (hasAiApiKey) Color(0xFF2E7D58) else Ink, fontWeight = FontWeight.Bold)
                Text("填写当前模型的 API Key 并仅在本机加密保存。AI 请求会由这台手机直接发送给模型服务，不再经由个人 Worker。", color = Muted, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 6.dp))
                if (!hasAiApiKey) {
                    OutlinedTextField(aiKey, { aiKey = it }, Modifier.fillMaxWidth().padding(top = 12.dp), label = { Text("${model.displayName} API Key") }, placeholder = { Text("请输入 API Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(15.dp))
                    Button(onClick = { onSaveAiProviderKey(aiKey) }, enabled = aiKey.trim().length >= 8, modifier = Modifier.fillMaxWidth().padding(top = 12.dp), colors = ButtonDefaults.buttonColors(containerColor = Ink)) { Text("保存 API Key") }
                } else {
                    Text("若切换模型，需要为新模型单独填写密钥。", color = Muted, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 10.dp))
                    Text("移除 API Key", color = Color(0xFF9B3F3F), fontSize = 13.sp, modifier = Modifier.padding(top = 14.dp).clickable(onClick = onClearAiProviderKey))
                }
            }
        }
        SectionTitle("微信读书")
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(19.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(16.dp)) {
                Text(if (connected) "已连接" else "尚未连接", color = if (connected) Color(0xFF2E7D58) else Ink, fontWeight = FontWeight.Bold)
                if (!connected) {
                    OutlinedTextField(key, { key = it }, Modifier.fillMaxWidth().padding(top = 12.dp), label = { Text("WEREAD API Key") }, placeholder = { Text("wrk-xxxxxxxx") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(15.dp))
                    Button(onClick = { onConnect(key) }, enabled = key.startsWith("wrk-") && !syncing, modifier = Modifier.fillMaxWidth().padding(top = 12.dp), colors = ButtonDefaults.buttonColors(containerColor = Ink)) { if (syncing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White) else Text("连接并测试") }
                } else {
                    Text("现在可以同步有笔记的书籍、划线、想法和阅读进度。", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                    Button(onClick = onSync, enabled = !syncing, modifier = Modifier.fillMaxWidth().padding(top = 12.dp), colors = ButtonDefaults.buttonColors(containerColor = Ink)) { if (syncing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White) else Text("立即同步微信读书") }
                    Text("断开连接", color = Color(0xFF9B3F3F), fontSize = 13.sp, modifier = Modifier.padding(top = 16.dp).clickable { onDisconnect() })
                }
            }
        }
        SectionTitle("本地数据库")
        ThoughtCard("书籍、划线、个人想法和成长记录保存在 Room 数据库中。同步后会自动在本机更新检索数据。", "隐私设计", "API Key：Android Keystore 加密 · 正文与语义分析：仅在本机处理")
    }
}

@Composable
private fun DisplayNameSettingsCard(displayName: String, onSave: (String) -> Unit) {
    var draft by remember(displayName) { mutableStateOf(displayName) }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(19.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(16.dp)) {
            Text("你希望我如何称呼你？", color = Ink, fontWeight = FontWeight.Bold)
            Text("默认是“新晨”，只保存在这台设备上，也会用于本地问候语。", color = Muted, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 5.dp))
            OutlinedTextField(draft, { draft = it.take(20) }, Modifier.fillMaxWidth().padding(top = 12.dp), label = { Text("显示名称") }, singleLine = true, shape = RoundedCornerShape(15.dp))
            Button(
                onClick = { onSave(draft) },
                enabled = draft.isNotBlank() && draft.trim() != displayName,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Ink),
            ) { Text("保存称呼") }
        }
    }
}

@Composable private fun SectionTitle(text: String) { Text(text, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 22.dp, bottom = 10.dp)) }

@Composable private fun ThoughtCard(content: String, meta: String, tags: String) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(19.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) { Column(Modifier.padding(16.dp)) { Text(meta, color = Gold, fontSize = 11.sp); Text(content, color = Ink, fontFamily = FontFamily.Serif, fontSize = 17.sp, lineHeight = 26.sp, modifier = Modifier.padding(vertical = 8.dp)); Text(tags, color = Muted, fontSize = 12.sp) } }
}
