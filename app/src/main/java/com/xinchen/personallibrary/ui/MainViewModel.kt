package com.xinchen.personallibrary.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.xinchen.personallibrary.data.LibraryRepository
import com.xinchen.personallibrary.data.EmbeddingSettingsStore
import com.xinchen.personallibrary.data.EmbeddedModelInstaller
import com.xinchen.personallibrary.data.AiModels
import com.xinchen.personallibrary.data.CitationDetail
import com.xinchen.personallibrary.data.CitationRepository
import com.xinchen.personallibrary.data.LocalEmbeddingRepository
import com.xinchen.personallibrary.data.ProfileRepository
import com.xinchen.personallibrary.data.PersonalizationReadiness
import com.xinchen.personallibrary.data.RetrievalPolicy
import com.xinchen.personallibrary.data.RecommendationRepository
import com.xinchen.personallibrary.data.RecommendationExplanationRepository
import com.xinchen.personallibrary.data.BookRelationRepository
import com.xinchen.personallibrary.data.BookContextSearchRepository
import com.xinchen.personallibrary.data.TimelinePeriod
import com.xinchen.personallibrary.data.TimelineDarkLine
import com.xinchen.personallibrary.data.DarkLineGenerationStatus
import com.xinchen.personallibrary.data.DailyRecallPolicy
import com.xinchen.personallibrary.data.RecallPoolEntry
import com.xinchen.personallibrary.data.TimelineGenerationResult
import com.xinchen.personallibrary.data.ViewpointCandidate
import com.xinchen.personallibrary.infrastructure.local.ViewpointChangeEntity
import com.xinchen.personallibrary.data.ViewpointEvolutionRepository
import com.xinchen.personallibrary.data.TimelineRepository
import com.xinchen.personallibrary.data.UserSettingsStore
import com.xinchen.personallibrary.data.AgentAction
import com.xinchen.personallibrary.data.AgentObservation
import com.xinchen.personallibrary.data.AgentRepository
import com.xinchen.personallibrary.data.AgentBookContext
import com.xinchen.personallibrary.data.AgentRelatedBookContext
import com.xinchen.personallibrary.data.LocalToolExecutor
import com.xinchen.personallibrary.data.ToolExecutionResult
import com.xinchen.personallibrary.data.ToolEvidence
import com.xinchen.personallibrary.infrastructure.local.AppDatabase
import com.xinchen.personallibrary.infrastructure.local.BookEntity
import com.xinchen.personallibrary.infrastructure.weread.WeReadGateway
import com.xinchen.personallibrary.infrastructure.ai.AiGateway
import com.xinchen.personallibrary.infrastructure.security.ApiKeyStore
import com.xinchen.personallibrary.feature.chat.ChatCommand
import com.xinchen.personallibrary.feature.chat.ChatCoordinator
import com.xinchen.personallibrary.feature.chat.ChatExecutionCoordinator
import com.xinchen.personallibrary.feature.chat.ChatExecutionRequest
import com.xinchen.personallibrary.feature.chat.ChatAgentStep
import com.xinchen.personallibrary.feature.chat.ChatHistoryRepository
import com.xinchen.personallibrary.feature.chat.ChatProgress
import com.xinchen.personallibrary.feature.chat.ChatRequest
import com.xinchen.personallibrary.feature.chat.ChatToolTrace
import com.xinchen.personallibrary.feature.chat.ChatToolFacade
import com.xinchen.personallibrary.feature.chat.DeterministicToolExecution
import com.xinchen.personallibrary.feature.chat.DynamicAgentExecution
import com.xinchen.personallibrary.feature.chat.PersonalRagExecution
import com.xinchen.personallibrary.feature.library.LibraryCoordinator
import com.xinchen.personallibrary.feature.recommendation.RecommendationCoordinator
import com.xinchen.personallibrary.feature.timeline.TimelineCoordinator
import com.xinchen.personallibrary.infrastructure.PersonalLibraryAppGraph
import java.time.Instant
import android.net.Uri
import android.util.Log
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

data class Thought(val id: Long, val content: String, val source: String, val mood: String, val date: String)

data class RecallCard(val kindLabel: String, val content: String, val date: String, val bookTitle: String, val bookId: String)

data class Book(val id: String, val title: String, val uri: String, val progress: Float = 0f, val author: String = "", val source: String = "local", val highlightCount: Int = 0, val reflectionCount: Int = 0, val coverUrl: String? = null, val intro: String = "", val category: String = "", val deepLink: String? = null, val readingState: String = "UNKNOWN", val readUpdateTime: Long = 0)
data class Highlight(val id: String, val chapter: String, val text: String, val date: String, val bookId: String = "", val bookTitle: String = "")
data class Reflection(val id: String, val chapter: String, val content: String, val highlightText: String?, val date: String, val bookId: String = "", val bookTitle: String = "")
data class AnalysisHit(val layer: String, val status: String, val bookTitle: String, val chapterTitle: String, val content: String, val score: Float? = null)
data class CitationCard(val citationId: String, val source: String, val excerpt: String, val reason: String)
data class AnswerSectionCard(val statement: String, val citations: List<CitationCard>)
data class ChatMessage(val id: String, val role: String, val content: String, val date: String, val citations: List<CitationCard> = emptyList(), val keyPoints: List<AnswerSectionCard> = emptyList(), val counterEvidence: List<AnswerSectionCard> = emptyList(), val uncertainty: String? = null, val responseMode: String = "DIRECT")
data class RetrievalTrace(val ownerType: String, val ownerId: String, val layer: String, val status: String, val source: String, val content: String, val score: Float, val sentToAi: Boolean)
data class ToolTrace(val toolId: String, val name: String, val reason: String, val resultSummary: String, val durationMs: Long, val succeeded: Boolean)
data class AgentStepTrace(val step: Int, val action: String, val reason: String, val toolId: String? = null)
data class ProfileCard(val id: String, val statement: String, val layer: String, val status: String, val confidence: Float, val updatedAt: String)
data class ProfileEvidenceCard(val source: String, val content: String, val date: String)
data class ProfileDetailCard(val profile: ProfileCard, val evidence: List<ProfileEvidenceCard>)
data class HomeRecommendation(val id: String, val book: Book, val fitType: String, val score: Float, val reasonNow: String, val matchedTopics: List<String>, val caveat: String)
data class RelatedBookCard(val book: Book, val relationType: String, val summary: String, val commonPoints: String, val conflictingPoints: String, val confidence: Float)
data class MainUiState(
    val thoughts: List<Thought> = emptyList(), val books: List<Book> = emptyList(), val activityTimestamps: List<Long> = emptyList(), val selectedBook: Book? = null,
    val highlights: List<Highlight> = emptyList(), val reflections: List<Reflection> = emptyList(), val isLoadingBook: Boolean = false,
    val libraryHighlights: List<Highlight> = emptyList(), val libraryReflections: List<Reflection> = emptyList(),
    val analysisChunkCount: Int = 0, val analysisResults: List<AnalysisHit> = emptyList(), val isIndexing: Boolean = false,
    val embeddedChunkCount: Int = 0, val selectedAiModelId: String = AiModels.DEFAULT_ID, val isEmbedding: Boolean = false,
    val hasLocalEmbeddingModel: Boolean = false, val hasLocalTokenizer: Boolean = false,
    val aiAnswer: String? = null, val answerUncertainty: String? = null, val answerMode: String = "DIRECT", val isAnswering: Boolean = false, val activeToolName: String? = null,
    val aiError: String? = null,
    val chatMessages: List<ChatMessage> = emptyList(), val pendingUserMessage: String? = null,
    val selectedCitation: CitationDetail? = null, val isCitationLoading: Boolean = false,
    val retrievalQuery: String = "", val retrievalTrace: List<RetrievalTrace> = emptyList(), val toolTrace: List<ToolTrace> = emptyList(), val agentTrace: List<AgentStepTrace> = emptyList(),
    val sentEvidenceCount: Int = 0, val sentProfileCount: Int = 0, val sentRecentMessageCount: Int = 0,
    val timelinePeriods: List<TimelinePeriod> = emptyList(), val timelineDarkLines: List<TimelineDarkLine> = emptyList(), val isTimelineLoading: Boolean = false,
    val viewpointCandidates: List<ViewpointCandidate> = emptyList(), val viewpointConfirmed: List<ViewpointChangeEntity> = emptyList(), val isViewpointLoading: Boolean = false,
    val dailyRecall: RecallCard? = null,
    val timelineDarkLineNotice: String? = null,
    val profileClaims: List<ProfileCard> = emptyList(), val selectedProfile: ProfileDetailCard? = null, val isProfileLoading: Boolean = false,
    val homeRecommendations: List<HomeRecommendation> = emptyList(),
    val selectedRecommendation: HomeRecommendation? = null,
    val relatedBooks: List<RelatedBookCard> = emptyList(),
    val aiContextBook: Book? = null,
    val personalizationReady: Boolean = false,
    val displayName: String = "新晨",
    val saveMessage: String? = null, val hasWeReadKey: Boolean = false, val hasAiApiKey: Boolean = false, val isSyncing: Boolean = false,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val appGraph = PersonalLibraryAppGraph(application, ::executeScopedBookSearch)
    private val dao = appGraph.dao
    private val apiKeyStore = appGraph.apiKeyStore
    private val repository = appGraph.libraryRepository
    private val localEmbeddingRepository = appGraph.localEmbeddingRepository
    private val profileRepository = appGraph.profileRepository
    private val agentRepository = appGraph.agentRepository
    private val citationRepository = appGraph.citationRepository
    private val timelineRepository = appGraph.timelineRepository
    private val viewpointEvolutionRepository = appGraph.viewpointEvolutionRepository
    private val bookContextSearchRepository = appGraph.bookContextSearchRepository
    private val localToolExecutor = appGraph.localToolExecutor
    private val recommendationRepository = appGraph.recommendationRepository
    private val recommendationExplanationRepository = appGraph.recommendationExplanationRepository
    private val bookRelationRepository = appGraph.bookRelationRepository
    private var bookRelationJob: Job? = null
    private val embeddingSettings = appGraph.embeddingSettings
    private val embeddedModelInstaller = appGraph.embeddedModelInstaller
    private val userSettings = appGraph.userSettings
    private val chatCoordinator = appGraph.chatCoordinator
    private val chatHistoryRepository = appGraph.chatHistoryRepository
    private val chatExecutionCoordinator = appGraph.chatExecutionCoordinator
    private val libraryCoordinator = appGraph.libraryCoordinator
    private val timelineCoordinator = appGraph.timelineCoordinator
    private val recommendationCoordinator = appGraph.recommendationCoordinator
    private val chatToolFacade = appGraph.chatToolFacade
    private val _uiState = MutableStateFlow(MainUiState(
        hasWeReadKey = apiKeyStore.getWeReadKey() != null,
        selectedAiModelId = embeddingSettings.getAiModelId(),
        hasAiApiKey = apiKeyStore.hasAiProviderKey(embeddingSettings.getAiModelId()),
        hasLocalEmbeddingModel = File(embeddingSettings.getModelPath()).isFile,
        hasLocalTokenizer = File(embeddingSettings.getTokenizerPath()).isFile,
        displayName = userSettings.getDisplayName(),
    ))
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.restoreConversation()
        }
        viewModelScope.launch {
            combine(repository.books, repository.thoughts, repository.analysisChunkCount) { books, thoughts, count ->
                val mappedBooks = books.map(BookEntity::toUiBook)
                val mappedThoughts = thoughts.map { Thought(it.id, it.content, it.source, it.mood, formatDate(it.createdAt)) }
                Triple(mappedBooks, mappedThoughts, count)
            }.collect { (books, thoughts, count) -> _uiState.update { state -> state.copy(books = books, thoughts = thoughts, analysisChunkCount = count, selectedBook = state.selectedBook?.let { selected -> books.find { book -> book.id == selected.id } ?: selected } ?: books.firstOrNull()) } }
        }
        viewModelScope.launch {
            combine(dao.observeAllHighlights(), dao.observeAllReflections(), repository.books, dao.observeThoughts()) { highlights, reflections, books, thoughts ->
                val titles = books.associate { it.id to it.title }
                val recallPool = highlights.map { RecallPoolEntry(it.id, DailyRecallPolicy.KIND_HIGHLIGHT, it.text, it.createdAt, it.bookId, titles[it.bookId].orEmpty()) } +
                    reflections.map { RecallPoolEntry(it.id, DailyRecallPolicy.KIND_REFLECTION, it.content, it.createdAt, it.bookId, titles[it.bookId].orEmpty()) } +
                    thoughts.map { RecallPoolEntry("thought:${it.id}", DailyRecallPolicy.KIND_THOUGHT, it.content, it.createdAt / 1000, null, "") }
                val recall = DailyRecallPolicy.pick(pool = recallPool, today = LocalDate.now())?.let { item ->
                    RecallCard(when (item.recallKind) { DailyRecallPolicy.KIND_HIGHLIGHT -> "划线"; DailyRecallPolicy.KIND_REFLECTION -> "想法"; else -> "记录" }, item.recallContent, formatUnixDate(item.recallAtSeconds), item.recallBookTitle, item.recallBookId.orEmpty())
                }
                Triple(
                    highlights.map { Highlight(it.id, it.chapterTitle.ifBlank { "全书划线" }, it.text, formatUnixDate(it.createdAt), it.bookId, titles[it.bookId].orEmpty()) },
                    reflections.map { Reflection(it.id, it.chapterTitle.ifBlank { "全书想法" }, it.content, it.highlightText, formatUnixDate(it.createdAt), it.bookId, titles[it.bookId].orEmpty()) },
                    recall,
                )
            }.collect { (highlights, reflections, recall) ->
                _uiState.update { it.copy(libraryHighlights = highlights, libraryReflections = reflections, dailyRecall = recall) }
            }
        }
        viewModelScope.launch { repository.activityTimestamps.collect { timestamps -> _uiState.update { it.copy(activityTimestamps = timestamps) } } }
        viewModelScope.launch { localEmbeddingRepository.embeddedChunkCount.collect { count -> _uiState.update { it.copy(embeddedChunkCount = count) } } }
        viewModelScope.launch { timelineRepository.periods.collect { periods -> _uiState.update { it.copy(timelinePeriods = periods) } } }
        viewModelScope.launch { timelineRepository.darkLines.collect { lines -> _uiState.update { it.copy(timelineDarkLines = lines) } } }
        viewModelScope.launch {
            combine(timelineRepository.periods, profileRepository.claims) { periods, claims ->
                PersonalizationReadiness.isReady(
                    periods.isNotEmpty(),
                    claims.any { it.id == ProfileRepository.NARRATIVE_ID && it.status != "REJECTED" },
                )
            }.collect { ready -> _uiState.update { it.copy(personalizationReady = ready) } }
        }
        viewModelScope.launch {
            recommendationRepository.homeRecommendations.collect { items ->
                _uiState.update { state ->
                    val mapped = items.take(3).map { item ->
                        HomeRecommendation(item.id, item.book.toUiBook(), item.fitType, item.score, item.reasonNow, item.matchedTopics, item.caveat)
                    }
                    state.copy(
                        homeRecommendations = mapped,
                        selectedRecommendation = state.selectedRecommendation?.let { selected -> mapped.find { it.id == selected.id } ?: selected },
                    )
                }
            }
        }
        viewModelScope.launch {
            profileRepository.claims.collect { claims ->
                _uiState.update { state -> state.copy(profileClaims = claims.map { claim ->
                    ProfileCard(claim.id, claim.statement, claim.layer, claim.status, claim.confidence, formatDateTime(claim.updatedAt))
                }) }
            }
        }
        viewModelScope.launch {
            repository.mainConversation.collect { messages ->
                _uiState.update { state -> state.copy(chatMessages = messages.map { item ->
                    val message = item.message
                    val citationCards = item.citations.associate { citation -> citation.citationId to
                        CitationCard(citation.citationId, listOf(citation.bookTitle, citation.chapterTitle).filter(String::isNotBlank).joinToString(" · ").ifBlank { citation.ownerType }, citation.contentSnapshot, citation.reason)
                    }
                    fun sections(type: String) = item.sections.filter { it.sectionType == type }.sortedBy { it.ordinal }.map { section ->
                        val ids = item.sectionCitations.filter { it.sectionType == type && it.ordinal == section.ordinal }.map { it.citationId }
                        AnswerSectionCard(section.content, ids.mapNotNull(citationCards::get))
                    }
                    val mode = sections("RESPONSE_MODE").firstOrNull()?.statement ?: if (citationCards.isNotEmpty()) "GROUNDED" else "DIRECT"
                    ChatMessage(message.id, message.role, message.content, formatDateTime(message.createdAt), citationCards.values.toList(), sections("KEY_POINT"), sections("COUNTER_EVIDENCE"), sections("UNCERTAINTY").firstOrNull()?.statement, mode)
                }) }
            }
        }
        viewModelScope.launch {
            runCatching { embeddedModelInstaller.ensureInstalled() }
                .onSuccess { installed ->
                    embeddingSettings.saveModelPath(installed.modelPath)
                    embeddingSettings.saveTokenizerPath(installed.tokenizerPath)
                    _uiState.update { it.copy(hasLocalEmbeddingModel = true, hasLocalTokenizer = true) }
                }
                .onFailure { error -> message("内置模型安装失败：${error.message ?: "未知错误"}") }
            runCatching { repository.ensureAnalysisIndex() }
                .onFailure { error -> message("索引检查失败：${error.message ?: "未知错误"}") }
            if (aiServiceUrl().isNotBlank()) generateTimeline(force = false, notify = false)
            if (_uiState.value.hasLocalEmbeddingModel && _uiState.value.hasLocalTokenizer) generateEmbeddings()
        }
    }

    fun saveThought(content: String, source: String, mood: String) {
        if (content.isBlank()) return
        viewModelScope.launch {
            libraryCoordinator.addThought(content.trim(), source.ifBlank { "随想" }, mood)
            message("已保存到本地数据库")
            if (aiServiceUrl().isNotBlank()) generateTimeline(force = true, notify = false)
            if (_uiState.value.hasLocalEmbeddingModel && _uiState.value.hasLocalTokenizer && !_uiState.value.isEmbedding) generateEmbeddings()
        }
    }

    fun importBook(uri: String, title: String) { viewModelScope.launch { libraryCoordinator.importBook(uri, title); message("《$title》已加入本地书架") } }
    fun selectBook(book: Book) = openBook(book, null)
    fun selectRecommendedBook(item: HomeRecommendation) = openBook(item.book, item)

    private fun openBook(book: Book, recommendation: HomeRecommendation?) {
        _uiState.update { it.copy(selectedBook = book, selectedRecommendation = recommendation, relatedBooks = emptyList(), isLoadingBook = true, highlights = emptyList(), reflections = emptyList()) }
        bookRelationJob?.cancel()
        bookRelationJob = viewModelScope.launch {
            bookRelationRepository.observe(book.id).collect { relations ->
                _uiState.update { state -> state.copy(relatedBooks = relations.map { item ->
                    RelatedBookCard(item.book.toUiBook(), item.relationType, item.summary, item.commonPoints, item.conflictingPoints, item.confidence)
                }) }
            }
        }
        viewModelScope.launch {
            runCatching { bookRelationRepository.refresh(book.id) }
            val highlights = repository.getHighlights(book.id).map { Highlight(it.id, it.chapterTitle.ifBlank { "未分类章节" }, it.text, formatUnixDate(it.createdAt), book.id, book.title) }
            val reflections = repository.getReflections(book.id).map { Reflection(it.id, it.chapterTitle.ifBlank { "全书想法" }, it.content, it.highlightText, formatUnixDate(it.createdAt), book.id, book.title) }
            _uiState.update { current -> if (current.selectedBook?.id == book.id) current.copy(highlights = highlights, reflections = reflections, isLoadingBook = false) else current }
        }
    }
    fun setAiBookContext(book: Book) { _uiState.update { it.copy(aiContextBook = book) } }
    fun clearAiBookContext() { _uiState.update { it.copy(aiContextBook = null) } }
    fun refreshRecommendations() {
        if (!_uiState.value.personalizationReady) return message(PersonalizationReadiness.REQUIRED_MESSAGE)
        viewModelScope.launch { runCatching { refreshAndExplainRecommendations(force = true) }.onFailure { message("推荐更新失败：${it.message ?: "未知错误"}") } }
    }
    private suspend fun refreshAndExplainRecommendations(force: Boolean) {
        recommendationCoordinator.refreshAndExplain(
            aiServiceUrl(),
            directAuthorization(),
            selectedModelId(),
            force,
        )
    }
    fun feedbackRecommendation(item: HomeRecommendation, action: String) {
        viewModelScope.launch {
            runCatching { recommendationCoordinator.recordFeedback(item.id, item.book.id, action) }
                .onSuccess { message(if (action == "NOT_INTERESTED") "已记住：不再推荐这本书" else "已换掉这条推荐") }
                .onFailure { message("推荐反馈保存失败：${it.message ?: "未知错误"}") }
        }
    }
    fun consumeMessage() { _uiState.update { it.copy(saveMessage = null) } }

    fun selectCitation(citationId: String) {
        _uiState.update { it.copy(selectedCitation = null, isCitationLoading = true) }
        viewModelScope.launch {
            runCatching { citationRepository.resolve(citationId) }
                .onSuccess { detail -> _uiState.update { it.copy(selectedCitation = detail, isCitationLoading = false, saveMessage = if (detail == null) "没有找到这条本地证据" else it.saveMessage) } }
                .onFailure { error -> _uiState.update { it.copy(isCitationLoading = false, saveMessage = "证据读取失败：${error.message ?: "未知错误"}") } }
        }
    }

    fun selectProfile(profile: ProfileCard) {
        _uiState.update { it.copy(selectedProfile = null, isProfileLoading = true) }
        viewModelScope.launch {
            runCatching { profileRepository.evidenceFor(profile.id) }
                .onSuccess { evidence ->
                    _uiState.update { state -> state.copy(
                        selectedProfile = ProfileDetailCard(profile, evidence.map { item ->
                            ProfileEvidenceCard(
                                listOf(item.bookTitle, item.chapterTitle).filter(String::isNotBlank).joinToString(" · ").ifBlank { item.sourceType },
                                item.content,
                                if (item.createdAt <= 0) "" else formatDateTime(if (item.createdAt < 10_000_000_000L) item.createdAt * 1000 else item.createdAt),
                            )
                        }),
                        isProfileLoading = false,
                    ) }
                }
                .onFailure { error -> _uiState.update { it.copy(isProfileLoading = false, saveMessage = "画像证据读取失败：${error.message ?: "未知错误"}") } }
        }
    }

    fun confirmProfile(id: String) = updateProfileStatus(id, "CONFIRMED", "已确认这条长期画像")
    fun rejectProfile(id: String) = updateProfileStatus(id, "REJECTED", "已拒绝这条画像，它不会再参与回答")
    fun deleteProfile(id: String) {
        viewModelScope.launch {
            runCatching { profileRepository.delete(id) }
                .onSuccess { _uiState.update { it.copy(selectedProfile = null, saveMessage = "画像及其关联已删除") } }
                .onFailure { error -> message("删除失败：${error.message ?: "未知错误"}") }
        }
    }

    private fun updateProfileStatus(id: String, status: String, success: String) {
        viewModelScope.launch {
            runCatching { if (status == "CONFIRMED") profileRepository.confirm(id) else profileRepository.reject(id) }
                .onSuccess {
                    _uiState.update { state -> state.copy(
                        selectedProfile = state.selectedProfile?.takeIf { it.profile.id == id }?.copy(profile = state.selectedProfile.profile.copy(status = status)),
                        saveMessage = success,
                    ) }
                    generateEmbeddings()
                }
                .onFailure { error -> message("画像更新失败：${error.message ?: "未知错误"}") }
        }
    }

    fun connectAndTestWeRead(apiKey: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            runCatching { libraryCoordinator.connectWeRead(apiKey.trim()) }
                .onSuccess { _uiState.update { it.copy(hasWeReadKey = true, isSyncing = false, saveMessage = "微信读书连接成功") } }
                .onFailure { error -> _uiState.update { it.copy(isSyncing = false, saveMessage = "连接失败：${error.message ?: "请检查 API Key 和网络"}") } }
        }
    }

    fun syncWeRead() {
        if (!libraryCoordinator.hasWeReadKey()) return message("请先连接微信读书")
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            runCatching { libraryCoordinator.syncWeRead() }
                .onSuccess { result ->
                    val canEmbedLocally = libraryCoordinator.hasLocalEmbeddingAssets()
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            saveMessage = "同步完成：${result.bookCount} 本书、${result.highlightCount} 条划线、${result.reflectionCount} 个想法",
                        )
                    }
                    val workerUrl = aiServiceUrl()
                    if (workerUrl.isBlank()) {
                        if (canEmbedLocally) generateEmbeddings()
                    } else launch {
                        runCatching { profileRepository.updateProfile(workerUrl, directAuthorization(), selectedModelId()) }
                        generateTimeline(force = true, notify = false)
                        if (canEmbedLocally) generateEmbeddings()
                    }
                }
                .onFailure { error -> _uiState.update { it.copy(isSyncing = false, saveMessage = "同步失败：${error.message ?: "未知错误"}") } }
        }
    }

    fun disconnectWeRead() { libraryCoordinator.disconnectWeRead(); _uiState.update { it.copy(hasWeReadKey = false, saveMessage = "已断开微信读书，本地数据仍然保留") } }
    fun rebuildAnalysisIndex() {
        viewModelScope.launch {
            _uiState.update { it.copy(isIndexing = true) }
            runCatching { libraryCoordinator.rebuildAnalysisIndex() }
                .onSuccess { count -> _uiState.update { it.copy(isIndexing = false, saveMessage = "本地分析索引已更新：$count 个片段") } }
                .onFailure { error -> _uiState.update { it.copy(isIndexing = false, saveMessage = "索引失败：${error.message ?: "未知错误"}") } }
        }
    }

    fun searchLocalAnalysis(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            val results = libraryCoordinator.searchAnalysis(query).map { AnalysisHit("EVIDENCE", "CONFIRMED", it.bookTitle, it.chapterTitle, it.content) }
            _uiState.update { it.copy(analysisResults = results, saveMessage = if (results.isEmpty()) "没有找到包含“$query”的原文" else null) }
        }
    }

    fun selectAiModel(modelId: String) {
        embeddingSettings.saveAiModelId(modelId)
        val selected = AiModels.find(modelId)
        _uiState.update {
            it.copy(
                selectedAiModelId = selected.id,
                hasAiApiKey = apiKeyStore.hasAiProviderKey(selected.id),
                saveMessage = "已切换到${selected.displayName}",
            )
        }
    }

    fun saveAiProviderKey(value: String) {
        val provider = selectedModelId()
        runCatching { apiKeyStore.saveAiProviderKey(provider, value) }
            .onSuccess {
                _uiState.update { it.copy(hasAiApiKey = true, saveMessage = "${AiModels.find(provider).displayName} API Key 已在本机加密保存") }
            }
            .onFailure { error -> _uiState.update { it.copy(saveMessage = error.message ?: "API Key 保存失败") } }
    }

    fun clearAiProviderKey() {
        val provider = selectedModelId()
        apiKeyStore.clearAiProviderKey(provider)
        _uiState.update { it.copy(hasAiApiKey = false, saveMessage = "已移除 ${AiModels.find(provider).displayName} API Key") }
    }

    private fun selectedModelId(): String = embeddingSettings.getAiModelId()

    private fun aiServiceUrl(): String = AiGateway.DIRECT_BASE_URL.takeIf { apiKeyStore.hasAiProviderKey(selectedModelId()) }.orEmpty()

    // DirectAiGateway reads the encrypted provider key itself. Keeping credentials out of HTTP headers
    // here prevents the key from reaching an old Worker URL by accident.
    private fun directAuthorization(): String? = null

    private fun currentAgentBookContext(): AgentBookContext? {
        val state = _uiState.value
        val book = state.aiContextBook ?: return null
        return AgentBookContext(
            book.id,
            book.title,
            book.author,
            book.category,
            book.intro,
            state.relatedBooks.map { related -> AgentRelatedBookContext(related.book.id, related.book.title, related.relationType) },
        )
    }

    private suspend fun executeScopedBookSearch(call: com.xinchen.personallibrary.data.ToolCall): ToolExecutionResult {
        val currentBookId = call.arguments["currentBookId"].orEmpty()
        if (currentBookId.isBlank()) return ToolExecutionResult(call.toolId, "请先从书籍详情页进入 AI，再围绕当前书籍提问。")
        return bookContextSearchRepository.search(
            embeddingSettings.getModelPath(),
            embeddingSettings.getTokenizerPath(),
            call.arguments["query"].orEmpty(),
            currentBookId,
        )
    }

    private fun executeScopedBookSearchDirect(query: String) {
        val book = _uiState.value.aiContextBook ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isAnswering = true, activeToolName = "书籍作用域检索", aiAnswer = null, aiError = null, pendingUserMessage = query, retrievalQuery = query, toolTrace = emptyList(), agentTrace = emptyList()) }
            runCatching { executeScopedBookSearch(com.xinchen.personallibrary.data.ToolCall("search_book_context", mapOf("query" to query, "currentBookId" to book.id, "currentBookTitle" to book.title))) }
                .onSuccess { result ->
                    chatHistoryRepository.saveToolResponse(query, result.content, result.evidence)
                    refreshEmbeddingsAfterChatSave()
                    _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, aiAnswer = result.content, answerMode = "TOOL_RESULT", toolTrace = listOf(ToolTrace(result.toolId, "书籍作用域检索", "当前书籍页面的本地限定检索", result.content.lineSequence().firstOrNull().orEmpty().take(120), 0, true))) }
                }
                .onFailure { error -> _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, aiError = error.message ?: "书籍作用域检索失败") }; persistLostUserMessage(query) }
        }
    }

    fun generateEmbeddings(showResult: Boolean = false) {
        if (!libraryCoordinator.hasLocalEmbeddingAssets()) return message("请先导入本地模型和分词器")
        viewModelScope.launch {
            _uiState.update { it.copy(isEmbedding = true) }
            runCatching {
                libraryCoordinator.rebuildEmbeddings { totalCompleted ->
                    _uiState.update { state -> state.copy(embeddedChunkCount = totalCompleted) }
                }
            }.onSuccess {
                _uiState.update { it.copy(isEmbedding = false, saveMessage = if (showResult) "本地检索数据已更新" else it.saveMessage) }
            }.onFailure { error ->
                _uiState.update { it.copy(isEmbedding = false, saveMessage = if (showResult) "本地检索数据更新暂停：${error.message ?: "未知错误"}" else it.saveMessage) }
            }
        }
    }

    fun semanticSearch(query: String) {
        if (query.isBlank()) return
        val state = _uiState.value
        when (val command = chatCoordinator.prepare(ChatRequest(query, state.displayName, state.personalizationReady, state.aiContextBook != null))) {
            is ChatCommand.PersonalizationRequired -> viewModelScope.launch {
                chatHistoryRepository.saveLocalResponse(query.trim(), command.message)
                refreshEmbeddingsAfterChatSave()
                _uiState.update {
                    it.copy(aiAnswer = command.message, answerUncertainty = null, answerMode = "CHAT", aiError = null, retrievalQuery = query, retrievalTrace = emptyList(), toolTrace = emptyList(), agentTrace = emptyList())
                }
            }
            is ChatCommand.Template -> viewModelScope.launch {
                chatHistoryRepository.saveLocalResponse(query.trim(), command.response)
                refreshEmbeddingsAfterChatSave()
                _uiState.update { it.copy(aiAnswer = command.response, answerUncertainty = null, answerMode = "CHAT", aiError = null, retrievalQuery = query, retrievalTrace = emptyList(), toolTrace = emptyList(), agentTrace = emptyList()) }
            }
            is ChatCommand.GeneralModel -> executeGeneralModel(query, command.reason)
            ChatCommand.DeterministicTool -> executeToolPlan(query)
            ChatCommand.DynamicAgent -> executeDynamicAgent(query)
            ChatCommand.PersonalRag -> executePersonalRag(query)
        }
    }

    fun saveDisplayName(value: String) {
        val normalized = userSettings.saveDisplayName(value)
        _uiState.update { it.copy(displayName = normalized, saveMessage = "以后我会称呼你为 $normalized") }
    }

    private fun persistLostUserMessage(query: String) {
        viewModelScope.launch {
            runCatching { chatHistoryRepository.saveUserMessage(query) }
                .onFailure { Log.e("XinchenChat", "Failed to persist user message", it) }
        }
    }

    private fun executeGeneralModel(query: String, reason: String) {
        val workerUrl = aiServiceUrl()
        if (workerUrl.isBlank()) {
            persistLostUserMessage(query)
            return message("请先在设置中填写当前模型的 API Key")
        }
        viewModelScope.launch {
            val steps = listOf(AgentStepTrace(1, AgentAction.ANSWER_GENERAL.name, reason))
            _uiState.update { it.copy(isAnswering = true, activeToolName = "正在生成通用回答", aiAnswer = null, aiError = null, pendingUserMessage = query, retrievalQuery = query, retrievalTrace = emptyList(), toolTrace = emptyList(), agentTrace = steps, sentEvidenceCount = 0, sentProfileCount = 0, sentRecentMessageCount = 0) }
            runCatching { chatExecutionCoordinator.generalAnswer(chatExecutionRequest(query, workerUrl), reason) }
                .onSuccess { finishAgentAnswer(query, it, emptyList(), emptyList(), steps) }
                .onFailure { error -> _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, aiError = error.message ?: "通用模型回答失败") }; persistLostUserMessage(query) }
        }
    }

    private fun executePersonalRag(query: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isAnswering = true, activeToolName = "正在检索个人知识", aiAnswer = null, aiError = null, pendingUserMessage = query, retrievalQuery = query, retrievalTrace = emptyList(), sentEvidenceCount = 0, sentProfileCount = 0, sentRecentMessageCount = 0) }
            runCatching { chatExecutionCoordinator.personalRag(chatExecutionRequest(query)) }
                .onSuccess { result -> handlePersonalRagResult(query, result) }
                .onFailure { error ->
                    Log.e("XinchenAi", "Local semantic retrieval failed", error)
                    _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, aiError = error.message ?: "未知错误", saveMessage = "语义检索失败：${error.message ?: "未知错误"}") }
                    persistLostUserMessage(query)
                }
        }
    }

    private fun executeDynamicAgent(query: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isAnswering = true, activeToolName = "正在规划下一步", aiAnswer = null, aiError = null, pendingUserMessage = query, retrievalQuery = query, retrievalTrace = emptyList(), toolTrace = emptyList(), agentTrace = emptyList(), sentEvidenceCount = 0, sentProfileCount = 0, sentRecentMessageCount = 0) }
            runCatching { chatExecutionCoordinator.dynamicAgent(chatExecutionRequest(query), ::applyChatProgress) }
                .onSuccess { result ->
                    when (result) {
                        is DynamicAgentExecution.NeedsLocalSearch -> {
                            _uiState.update { it.copy(toolTrace = result.tools.map { trace -> trace.toUiTrace() }, agentTrace = result.steps.map { step -> step.toUiTrace() }) }
                            if (result.useScopedBookSearch) executeScopedBookSearchDirect(query) else executePersonalRag(query)
                        }
                        is DynamicAgentExecution.Answer -> finishAgentAnswer(query, result.answer, result.observations, result.tools.map { trace -> trace.toUiTrace() }, result.steps.map { step -> step.toUiTrace() })
                        is DynamicAgentExecution.Refusal -> {
                            val response = "这个请求无法在当前只读工具和安全边界内完成。"
                            chatHistoryRepository.saveLocalResponse(query, response)
                            refreshEmbeddingsAfterChatSave()
                            _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, aiAnswer = response, answerUncertainty = null, answerMode = "REFUSAL", toolTrace = result.tools.map { trace -> trace.toUiTrace() }, agentTrace = result.steps.map { step -> step.toUiTrace() }) }
                        }
                    }
                }
                .onFailure { error ->
                Log.e("XinchenAi", "Dynamic ReAct failed", error)
                _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, aiError = error.message ?: "动态工具调度失败") }
                persistLostUserMessage(query)
            }
        }
    }

    private suspend fun finishAgentAnswer(
        query: String,
        answer: com.xinchen.personallibrary.data.GroundedAnswer,
        observations: List<AgentObservation>,
        tools: List<ToolTrace>,
        steps: List<AgentStepTrace>,
    ) {
        val evidence = observations.flatMap(AgentObservation::evidence).distinctBy(ToolEvidence::ownerId)
        chatHistoryRepository.saveStructuredAgentResponse(query, answer, evidence)
        refreshEmbeddingsAfterChatSave()
        _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, aiAnswer = answer.answer, answerUncertainty = answer.uncertainty.takeIf(String::isNotBlank), answerMode = answer.responseMode, aiError = null, toolTrace = tools, agentTrace = steps) }
        if (observations.isNotEmpty() && aiServiceUrl().isNotBlank()) generateTimeline(force = true, notify = false)
    }

    private fun executeToolPlan(query: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isAnswering = true, activeToolName = "正在执行本地工具", aiAnswer = null, aiError = null, pendingUserMessage = query, retrievalQuery = query, retrievalTrace = emptyList(), toolTrace = emptyList(), agentTrace = emptyList(), sentEvidenceCount = 0, sentProfileCount = 0, sentRecentMessageCount = 0) }
            runCatching { chatExecutionCoordinator.deterministicTools(chatExecutionRequest(query), ::executeAgentTool) }
                .onSuccess { result ->
                    when (result) {
                        null -> {
                            _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null) }
                            executeDynamicAgent(query)
                        }
                        is DeterministicToolExecution.Invalid -> {
                            _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, toolTrace = result.traces.map { trace -> trace.toUiTrace() }) }
                            executeDynamicAgent(query)
                        }
                        is DeterministicToolExecution.Grounded -> finishAgentAnswer(
                            query,
                            result.answer,
                            result.observations,
                            result.traces.map { trace -> trace.toUiTrace() },
                            listOf(AgentStepTrace(1, "DETERMINISTIC_TOOL", "确定性工具计划")),
                        )
                        is DeterministicToolExecution.Direct -> {
                            chatHistoryRepository.saveToolResponse(query, result.response, result.evidence)
                            refreshEmbeddingsAfterChatSave()
                            _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, aiAnswer = result.response, answerUncertainty = null, answerMode = "TOOL_RESULT", aiError = null, toolTrace = result.traces.map { trace -> trace.toUiTrace() }) }
                        }
                    }
                }
                .onFailure { error ->
                    _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, aiError = error.message ?: "本地工具执行失败") }
                    persistLostUserMessage(query)
                }
        }
    }

    private fun chatExecutionRequest(query: String, workerUrl: String = aiServiceUrl()): ChatExecutionRequest {
        val state = _uiState.value
        val modelPath = embeddingSettings.getModelPath()
        val tokenizerPath = embeddingSettings.getTokenizerPath()
        return ChatExecutionRequest(
            query = query,
            workerUrl = workerUrl,
            authorization = directAuthorization(),
            modelProvider = selectedModelId(),
            modelPath = modelPath,
            tokenizerPath = tokenizerPath,
            embeddedChunkCount = state.embeddedChunkCount,
            embeddingAssetsAvailable = File(modelPath).isFile && File(tokenizerPath).isFile,
            currentBook = currentAgentBookContext(),
        )
    }

    private suspend fun handlePersonalRagResult(query: String, result: PersonalRagExecution) {
        when (result) {
            is PersonalRagExecution.SetupRequired -> {
                _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null) }
                message(result.message)
            }
            is PersonalRagExecution.Direct -> {
                val hit = result.hit
                val response = buildString {
                    append("我在本地知识库中找到了这条内容：\n\n").append(hit.content)
                    val source = listOf(hit.bookTitle, hit.chapterTitle).filter(String::isNotBlank).joinToString(" · ")
                    if (source.isNotBlank()) append("\n\n来源：").append(source)
                }
                updateRetrievalTrace(result.retrieved, listOf(hit))
                _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, aiAnswer = response, answerUncertainty = null, answerMode = "DIRECT", analysisResults = listOf(AnalysisHit(hit.layer, hit.status, hit.bookTitle, hit.chapterTitle, hit.content, hit.score))) }
                chatHistoryRepository.saveLocalResponse(query, response, hit)
                refreshEmbeddingsAfterChatSave()
            }
            is PersonalRagExecution.Fallback -> {
                updateRetrievalTrace(result.retrieved, result.selected)
                _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, analysisResults = result.selected.map { hit -> AnalysisHit(hit.layer, hit.status, hit.bookTitle, hit.chapterTitle, hit.content, hit.score) }, saveMessage = if (result.selected.isEmpty()) "没有找到足够相关的内容" else null) }
            }
            is PersonalRagExecution.Grounded -> {
                updateRetrievalTrace(result.retrieved, result.selected)
                _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, aiAnswer = result.answer.answer, answerUncertainty = result.answer.uncertainty.takeIf(String::isNotBlank), answerMode = result.answer.responseMode, analysisResults = result.selected.filter { hit -> hit.ownerType != "PROFILE" }.take(8).map { hit -> AnalysisHit(hit.layer, hit.status, hit.bookTitle, hit.chapterTitle, hit.content, hit.score) }) }
                chatHistoryRepository.saveGroundedRagResponse(query, result.answer, result.selected)
                viewModelScope.launch {
                    val workerUrl = aiServiceUrl()
                    if (workerUrl.isNotBlank()) runCatching { timelineCoordinator.generate(workerUrl, directAuthorization(), true, selectedModelId()) }
                    generateEmbeddings()
                }
            }
        }
    }

    private fun applyChatProgress(progress: ChatProgress) {
        _uiState.update { state -> when (progress) {
            is ChatProgress.Planning -> state.copy(activeToolName = "正在规划第 ${progress.step} 步")
            is ChatProgress.ActiveTool -> state.copy(activeToolName = progress.name)
            is ChatProgress.ToolTrace -> state.copy(toolTrace = progress.items.map { trace -> trace.toUiTrace() })
            is ChatProgress.AgentTrace -> state.copy(agentTrace = progress.items.map { step -> step.toUiTrace() })
        } }
    }

    private fun ChatToolTrace.toUiTrace() = ToolTrace(toolId, name, reason, resultSummary, durationMs, succeeded)
    private fun ChatAgentStep.toUiTrace() = AgentStepTrace(step, action, reason, toolId)
    private fun refreshEmbeddingsAfterChatSave() {
        if (_uiState.value.hasLocalEmbeddingModel && _uiState.value.hasLocalTokenizer) generateEmbeddings()
    }

    private suspend fun executeAgentTool(call: com.xinchen.personallibrary.data.ToolCall): ToolExecutionResult {
        val outcome = chatToolFacade.execute(call, chatExecutionRequest(call.arguments["query"].orEmpty()))
        outcome.selectedModelId?.let { modelId -> _uiState.update { it.copy(selectedAiModelId = modelId) } }
        outcome.timelineGeneration?.let { generated -> _uiState.update { it.copy(timelineDarkLineNotice = generated.darkLineNotice()) } }
        return outcome.result
    }

    fun endConversation() {
        if (_uiState.value.isAnswering) return message("请等待当前回答完成")
        viewModelScope.launch {
            runCatching { chatHistoryRepository.endConversation() }
                .onSuccess { summary ->
                    _uiState.update { it.copy(aiAnswer = null, aiError = null, retrievalTrace = emptyList(), toolTrace = emptyList(), saveMessage = if (summary == null) "当前没有需要沉淀的对话" else "本轮对话已沉淀到知识库") }
                    if (summary != null) {
                        val workerUrl = aiServiceUrl()
                        if (workerUrl.isNotBlank()) {
                            runCatching { timelineCoordinator.generate(workerUrl, directAuthorization(), true, selectedModelId()) }
                                .onFailure { error -> Log.e("XinchenTimeline", "Timeline refresh after conversation failed", error) }
                        }
                        generateEmbeddings()
                    }
                }
                .onFailure { error -> message("结束对话失败：${error.message ?: "未知错误"}") }
        }
    }

    private fun updateRetrievalTrace(results: List<com.xinchen.personallibrary.data.LayeredSemanticHit>, selected: List<com.xinchen.personallibrary.data.LayeredSemanticHit>) {
        val sentIds = selected.mapTo(hashSetOf()) { it.ownerType to it.ownerId }
        _uiState.update { current -> current.copy(
            retrievalTrace = results.map { hit -> RetrievalTrace(hit.ownerType, hit.ownerId, hit.layer, hit.status, listOf(hit.bookTitle, hit.chapterTitle).filter(String::isNotBlank).joinToString(" · "), hit.content, hit.score, (hit.ownerType to hit.ownerId) in sentIds) },
            sentEvidenceCount = selected.count { it.ownerType != "PROFILE" },
            sentProfileCount = selected.count { it.ownerType == "PROFILE" },
            sentRecentMessageCount = current.chatMessages.takeLast(12).size,
        ) }
    }

    fun refreshViewpoints() {
        viewModelScope.launch {
            _uiState.update { it.copy(isViewpointLoading = true) }
            runCatching { viewpointEvolutionRepository.snapshot() }
                .onSuccess { (candidates, decided) -> _uiState.update { it.copy(isViewpointLoading = false, viewpointCandidates = candidates, viewpointConfirmed = decided) } }
                .onFailure { error ->
                    Log.e("XinchenViewpoint", "Viewpoint candidates failed", error)
                    _uiState.update { it.copy(isViewpointLoading = false) }
                }
        }
    }

    fun confirmViewpointChange(candidate: ViewpointCandidate, type: String, reason: String) {
        viewModelScope.launch {
            runCatching { viewpointEvolutionRepository.confirm(candidate, type, reason) }
                .onSuccess { message("已记录这次观点变化") ; refreshViewpoints() }
                .onFailure { message("保存观点变化失败：${it.message ?: "未知错误"}") }
        }
    }

    fun dismissViewpointCandidate(candidate: ViewpointCandidate, reason: String = "") {
        viewModelScope.launch {
            runCatching { viewpointEvolutionRepository.dismiss(candidate, reason) }
                .onSuccess { refreshViewpoints() }
                .onFailure { message("操作失败：${it.message ?: "未知错误"}") }
        }
    }

    fun refreshTimeline() = generateTimeline(force = true, notify = true)

    private fun generateTimeline(force: Boolean, notify: Boolean) {
        val workerUrl = aiServiceUrl()
        if (workerUrl.isBlank()) {
            if (notify) _uiState.update { it.copy(saveMessage = "请先在设置中填写当前模型的 API Key，再生成细流长廊。") }
            return
        }
        if (_uiState.value.isTimelineLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isTimelineLoading = true) }
            runCatching {
                timelineCoordinator.generate(workerUrl, directAuthorization(), force, selectedModelId())
            }
                .onSuccess { result ->
                    _uiState.update {
                        it.copy(
                            isTimelineLoading = false,
                            timelineDarkLineNotice = result.darkLineNotice(),
                            saveMessage = if (notify) result.timelineMessage() else it.saveMessage,
                        )
                    }
                    launch {
                        runCatching { refreshAndExplainRecommendations(force = force) }
                            .onFailure { error -> Log.e("XinchenRecommendation", "Recommendation refresh after timeline failed", error) }
                    }
                    refreshViewpoints()
                    launch {
                        runCatching {
                            repository.rebuildAnalysisIndex()
                            generateEmbeddings(showResult = false)
                        }.onFailure { error -> Log.e("XinchenTimeline", "Post-timeline reindex failed", error) }
                    }
                }
                .onFailure { error ->
                    Log.e("XinchenTimeline", "Timeline generation failed", error)
                    val failure = "细流长廊生成失败：${error.message ?: "未知错误"}"
                    _uiState.update { it.copy(isTimelineLoading = false, timelineDarkLineNotice = failure, saveMessage = if (notify) failure else it.saveMessage) }
                }
        }
    }

    private fun TimelineGenerationResult.darkLineNotice(): String? = when (darkLineStatus) {
        DarkLineGenerationStatus.UNSUPPORTED -> "当前 AI 服务尚未支持细流长廊，月度小传不受影响。请更新服务后重试。"
        DarkLineGenerationStatus.AVAILABLE_WITH_REJECTIONS -> "已保留 $darkLineEntries 条合格暗线；另有 $darkLineEntriesRejected 条把非用户表达误写为用户观点的内容被安全拦截。"
        DarkLineGenerationStatus.REJECTED_UNSAFE_OUTPUT -> "AI 返回的暗线没有通过证据校验，已安全拦截，没有把书摘或其他非用户表达写成你的观点。请重新生成。"
        DarkLineGenerationStatus.INSUFFICIENT_EVIDENCE -> "暗线生成已经完成，但现有记录还不足以形成可验证的暗线条目。"
        DarkLineGenerationStatus.NO_EVIDENCE -> "还没有可用于生成暗线的个人记录。"
        DarkLineGenerationStatus.AVAILABLE, DarkLineGenerationStatus.ALREADY_CURRENT -> null
    }

    private fun TimelineGenerationResult.timelineMessage(): String = when (darkLineStatus) {
        DarkLineGenerationStatus.UNSUPPORTED -> "月度小传已更新，但细流长廊服务尚未上线。"
        DarkLineGenerationStatus.AVAILABLE_WITH_REJECTIONS -> "时间轴已更新：保留 $darkLineEntries 条暗线，安全拦截 $darkLineEntriesRejected 条违规内容。"
        DarkLineGenerationStatus.REJECTED_UNSAFE_OUTPUT -> "暗线输出未通过证据校验，已安全拦截，请重新生成。"
        DarkLineGenerationStatus.INSUFFICIENT_EVIDENCE -> "时间轴已更新；当前证据暂未形成暗线条目。"
        DarkLineGenerationStatus.NO_EVIDENCE -> "没有可用于更新时间轴的个人记录。"
        DarkLineGenerationStatus.ALREADY_CURRENT -> "思想时间轴已经是最新状态，共 $darkLineEntries 条暗线记录。"
        DarkLineGenerationStatus.AVAILABLE -> "思想时间轴已更新：$monthlyPeriodsGenerated 个月度小传，$darkLineEntries 条暗线记录。"
    }

    fun importEmbeddingModel(uri: Uri) = importPrivateFile(uri, "embeddinggemma.tflite") { path ->
        embeddingSettings.saveModelPath(path)
        _uiState.update { it.copy(hasLocalEmbeddingModel = true, saveMessage = "本地 Embedding 模型已导入") }
    }

    fun importEmbeddingTokenizer(uri: Uri) = importPrivateFile(uri, "sentencepiece.model") { path ->
        embeddingSettings.saveTokenizerPath(path)
        _uiState.update { it.copy(hasLocalTokenizer = true, saveMessage = "本地分词器已导入") }
    }

    private fun importPrivateFile(uri: Uri, fileName: String, onSaved: (String) -> Unit) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val directory = File(getApplication<Application>().filesDir, "embedding").apply { mkdirs() }
                val destination = File(directory, fileName)
                getApplication<Application>().contentResolver.openInputStream(uri).use { input ->
                    requireNotNull(input) { "无法读取所选文件" }
                    destination.outputStream().use(input::copyTo)
                }
                require(destination.length() > 0) { "所选文件为空" }
                destination.absolutePath
            }.onSuccess(onSaved).onFailure { error -> message("导入失败：${error.message ?: "未知错误"}") }
        }
    }

    override fun onCleared() {
        localEmbeddingRepository.close()
        super.onCleared()
    }
    private fun message(value: String) { _uiState.update { it.copy(saveMessage = value) } }
    private fun formatDate(epochMillis: Long): String = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("M 月 d 日"))
    private fun formatDateTime(epochMillis: Long): String = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("M月d日 HH:mm"))
    private fun formatUnixDate(seconds: Long): String = if (seconds <= 0) "" else Instant.ofEpochSecond(seconds).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
}

private fun BookEntity.toUiBook() = Book(
    id = id,
    title = title,
    uri = localUri.orEmpty(),
    progress = readingProgress,
    author = author,
    source = source,
    highlightCount = highlightCount,
    reflectionCount = reflectionCount,
    coverUrl = coverUrl,
    intro = intro,
    category = category,
    deepLink = deepLink,
    readingState = readingState,
    readUpdateTime = readUpdateTime,
)
