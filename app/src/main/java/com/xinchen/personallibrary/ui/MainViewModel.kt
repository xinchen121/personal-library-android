package com.xinchen.personallibrary.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.xinchen.personallibrary.data.LibraryRepository
import com.xinchen.personallibrary.data.EmbeddingRepository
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
import com.xinchen.personallibrary.data.TimelineGenerationResult
import com.xinchen.personallibrary.data.TimelineRepository
import com.xinchen.personallibrary.data.ChatRouter
import com.xinchen.personallibrary.data.ChatRoute
import com.xinchen.personallibrary.data.GreetingTemplatePool
import com.xinchen.personallibrary.data.UserSettingsStore
import com.xinchen.personallibrary.data.AgentPlanner
import com.xinchen.personallibrary.data.AgentAction
import com.xinchen.personallibrary.data.AgentObservation
import com.xinchen.personallibrary.data.AgentRepository
import com.xinchen.personallibrary.data.AgentBookContext
import com.xinchen.personallibrary.data.AgentRelatedBookContext
import com.xinchen.personallibrary.data.LocalToolExecutor
import com.xinchen.personallibrary.data.ToolExecutionResult
import com.xinchen.personallibrary.data.ToolEvidence
import com.xinchen.personallibrary.data.ToolResultValidator
import com.xinchen.personallibrary.data.local.AppDatabase
import com.xinchen.personallibrary.data.local.BookEntity
import com.xinchen.personallibrary.data.local.MessageCitationEntity
import com.xinchen.personallibrary.data.local.MessageAnswerSectionEntity
import com.xinchen.personallibrary.data.local.AnswerSectionCitationEntity
import com.xinchen.personallibrary.data.remote.EmbeddingGateway
import com.xinchen.personallibrary.data.remote.WeReadGateway
import com.xinchen.personallibrary.data.remote.AiGateway
import com.xinchen.personallibrary.data.security.ApiKeyStore
import com.xinchen.personallibrary.BuildConfig
import java.time.Instant
import android.net.Uri
import android.util.Log
import java.io.File
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

data class Thought(val id: Long, val content: String, val source: String, val mood: String, val date: String)
data class Book(val id: String, val title: String, val uri: String, val progress: Float = 0f, val author: String = "", val source: String = "local", val highlightCount: Int = 0, val reflectionCount: Int = 0, val coverUrl: String? = null, val intro: String = "", val category: String = "", val deepLink: String? = null, val readingState: String = "UNKNOWN")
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
    val embeddedChunkCount: Int = 0, val workerUrl: String = "", val selectedAiModelId: String = AiModels.DEFAULT_ID, val isEmbedding: Boolean = false,
    val hasLocalEmbeddingModel: Boolean = false, val hasLocalTokenizer: Boolean = false,
    val aiAnswer: String? = null, val answerUncertainty: String? = null, val answerMode: String = "DIRECT", val isAnswering: Boolean = false, val activeToolName: String? = null,
    val aiError: String? = null,
    val chatMessages: List<ChatMessage> = emptyList(), val pendingUserMessage: String? = null,
    val selectedCitation: CitationDetail? = null, val isCitationLoading: Boolean = false,
    val retrievalQuery: String = "", val retrievalTrace: List<RetrievalTrace> = emptyList(), val toolTrace: List<ToolTrace> = emptyList(), val agentTrace: List<AgentStepTrace> = emptyList(),
    val sentEvidenceCount: Int = 0, val sentProfileCount: Int = 0, val sentRecentMessageCount: Int = 0,
    val timelinePeriods: List<TimelinePeriod> = emptyList(), val timelineDarkLines: List<TimelineDarkLine> = emptyList(), val isTimelineLoading: Boolean = false,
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
    private val dao = AppDatabase.get(application).libraryDao()
    private val repository = LibraryRepository(dao, WeReadGateway.create())
    private val embeddingRepository = EmbeddingRepository(dao, EmbeddingGateway.create())
    private val localEmbeddingRepository = LocalEmbeddingRepository(dao)
    private val profileRepository = ProfileRepository(dao, AiGateway.create())
    private val agentRepository = AgentRepository(AiGateway.create())
    private val citationRepository = CitationRepository(dao)
    private val timelineRepository = TimelineRepository(dao, AiGateway.create())
    private val bookContextSearchRepository = BookContextSearchRepository(dao, localEmbeddingRepository)
    private val localToolExecutor = LocalToolExecutor(dao, ::executeScopedBookSearch)
    private val recommendationRepository = RecommendationRepository(dao)
    private val recommendationExplanationRepository = RecommendationExplanationRepository(dao, AiGateway.create())
    private val bookRelationRepository = BookRelationRepository(dao)
    private var bookRelationJob: Job? = null
    private val embeddingSettings = EmbeddingSettingsStore(application)
    private val embeddedModelInstaller = EmbeddedModelInstaller(application)
    private val apiKeyStore = ApiKeyStore(application)
    private val userSettings = UserSettingsStore(application)
    private val _uiState = MutableStateFlow(MainUiState(
        hasWeReadKey = apiKeyStore.getWeReadKey() != null,
        workerUrl = embeddingSettings.getWorkerUrl(),
        selectedAiModelId = embeddingSettings.getAiModelId(),
        hasAiApiKey = apiKeyStore.hasAiProviderKey(embeddingSettings.getAiModelId()),
        hasLocalEmbeddingModel = File(embeddingSettings.getModelPath()).isFile,
        hasLocalTokenizer = File(embeddingSettings.getTokenizerPath()).isFile,
        displayName = userSettings.getDisplayName(),
    ))
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        // 朋友测试版的访问令牌由私有构建配置提供。每次启动都与构建值同步，
        // 避免 Cloudflare 轮换令牌后，升级安装仍继续使用 SharedPreferences 中的旧值。
        if (BuildConfig.FRIEND_APP_AUTH_TOKEN.length >= 24 &&
            apiKeyStore.getAiWorkerToken() != BuildConfig.FRIEND_APP_AUTH_TOKEN
        ) {
            apiKeyStore.saveAiWorkerToken(BuildConfig.FRIEND_APP_AUTH_TOKEN)
        }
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
            combine(dao.observeAllHighlights(), dao.observeAllReflections(), repository.books) { highlights, reflections, books ->
                val titles = books.associate { it.id to it.title }
                Pair(
                    highlights.map { Highlight(it.id, it.chapterTitle.ifBlank { "全书划线" }, it.text, formatUnixDate(it.createdAt), it.bookId, titles[it.bookId].orEmpty()) },
                    reflections.map { Reflection(it.id, it.chapterTitle.ifBlank { "全书想法" }, it.content, it.highlightText, formatUnixDate(it.createdAt), it.bookId, titles[it.bookId].orEmpty()) },
                )
            }.collect { (highlights, reflections) ->
                _uiState.update { it.copy(libraryHighlights = highlights, libraryReflections = reflections) }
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
            if (embeddingSettings.getWorkerUrl().isNotBlank()) generateTimeline(force = false, notify = false)
            if (_uiState.value.hasLocalEmbeddingModel && _uiState.value.hasLocalTokenizer) generateEmbeddings()
        }
    }

    fun saveThought(content: String, source: String, mood: String) {
        if (content.isBlank()) return
        viewModelScope.launch {
            repository.addThought(content.trim(), source.ifBlank { "随想" }, mood)
            message("已保存到本地数据库")
            if (embeddingSettings.getWorkerUrl().isNotBlank()) generateTimeline(force = true, notify = false)
            if (_uiState.value.hasLocalEmbeddingModel && _uiState.value.hasLocalTokenizer && !_uiState.value.isEmbedding) generateEmbeddings()
        }
    }

    fun importBook(uri: String, title: String) { viewModelScope.launch { repository.addLocalBook(uri, title); message("《$title》已加入本地书架") } }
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
        val cards = recommendationRepository.refreshHome(force = force)
        if (cards.isEmpty()) return
        recommendationExplanationRepository.enrich(
            embeddingSettings.getWorkerUrl(),
            workerAuthorization(),
            selectedModelId(),
            cards,
        )
    }
    fun feedbackRecommendation(item: HomeRecommendation, action: String) {
        viewModelScope.launch {
            runCatching { recommendationRepository.recordFeedback(item.id, item.book.id, action) }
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
                .onSuccess { result ->
                    val canEmbedLocally = File(embeddingSettings.getModelPath()).isFile &&
                        File(embeddingSettings.getTokenizerPath()).isFile
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            saveMessage = "同步完成：${result.bookCount} 本书、${result.highlightCount} 条划线、${result.reflectionCount} 个想法",
                        )
                    }
                    val workerUrl = embeddingSettings.getWorkerUrl()
                    if (workerUrl.isBlank()) {
                        if (canEmbedLocally) generateEmbeddings()
                    } else launch {
                        runCatching { profileRepository.updateProfile(workerUrl, workerAuthorization(), selectedModelId()) }
                        generateTimeline(force = true, notify = false)
                        if (canEmbedLocally) generateEmbeddings()
                    }
                }
                .onFailure { error -> _uiState.update { it.copy(isSyncing = false, saveMessage = "同步失败：${error.message ?: "未知错误"}") } }
        }
    }

    fun disconnectWeRead() { apiKeyStore.clearWeReadKey(); _uiState.update { it.copy(hasWeReadKey = false, saveMessage = "已断开微信读书，本地数据仍然保留") } }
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
            val results = repository.searchAnalysis(query).map { AnalysisHit("EVIDENCE", "CONFIRMED", it.bookTitle, it.chapterTitle, it.content) }
            _uiState.update { it.copy(analysisResults = results, saveMessage = if (results.isEmpty()) "没有找到包含“$query”的原文" else null) }
        }
    }

    fun saveWorkerUrl(url: String) {
        embeddingSettings.saveWorkerUrl(url)
        _uiState.update { it.copy(workerUrl = embeddingSettings.getWorkerUrl(), saveMessage = "Embedding 服务地址已保存") }
    }

    fun saveAiConnection(url: String, token: String) {
        embeddingSettings.saveWorkerUrl(url)
        apiKeyStore.saveAiWorkerToken(token)
        _uiState.update { it.copy(workerUrl = embeddingSettings.getWorkerUrl(), saveMessage = "AI服务连接已安全保存") }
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

    private fun workerAuthorization(): String? = apiKeyStore.getAiWorkerToken()?.let { "Bearer $it" }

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
                    persistToolResponse(query, result.content, result.evidence)
                    _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, aiAnswer = result.content, answerMode = "TOOL_RESULT", toolTrace = listOf(ToolTrace(result.toolId, "书籍作用域检索", "当前书籍页面的本地限定检索", result.content.lineSequence().firstOrNull().orEmpty().take(120), 0, true))) }
                }
                .onFailure { error -> _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, aiError = error.message ?: "书籍作用域检索失败") } }
        }
    }

    fun generateEmbeddings(showResult: Boolean = false) {
        val modelPath = embeddingSettings.getModelPath()
        val tokenizerPath = embeddingSettings.getTokenizerPath()
        if (!File(modelPath).isFile || !File(tokenizerPath).isFile) return message("请先导入本地模型和分词器")
        viewModelScope.launch {
            _uiState.update { it.copy(isEmbedding = true) }
            runCatching {
                localEmbeddingRepository.embedAll(modelPath, tokenizerPath) { totalCompleted ->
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
        val initialRoute = ChatRouter.decide(query)
        if (
            !_uiState.value.personalizationReady &&
            PersonalizationReadiness.requiresTimeline(initialRoute.route, initialRoute.toolId, _uiState.value.aiContextBook != null)
        ) {
            _uiState.update {
                it.copy(
                    aiAnswer = PersonalizationReadiness.REQUIRED_MESSAGE,
                    answerUncertainty = null,
                    answerMode = "CHAT",
                    aiError = null,
                    retrievalQuery = query,
                    retrievalTrace = emptyList(),
                    toolTrace = emptyList(),
                    agentTrace = emptyList(),
                )
            }
            return
        }
        if (initialRoute.route == ChatRoute.TEMPLATE) {
            val response = GreetingTemplatePool.render(name = _uiState.value.displayName)
            viewModelScope.launch {
                persistLocalResponse(query.trim(), response)
                _uiState.update { it.copy(aiAnswer = response, answerUncertainty = null, answerMode = "CHAT", aiError = null, retrievalQuery = query, retrievalTrace = emptyList(), toolTrace = emptyList(), agentTrace = emptyList()) }
            }
            return
        }
        if (initialRoute.route == ChatRoute.TOOL) {
            executeToolPlan(query)
            return
        }
        if (initialRoute.route == ChatRoute.GENERAL_MODEL) {
            executeGeneralModel(query, initialRoute.reason)
            return
        }
        if (initialRoute.route == ChatRoute.AGENT) {
            executeDynamicAgent(query)
            return
        }
        executePersonalRag(query)
    }

    fun saveDisplayName(value: String) {
        val normalized = userSettings.saveDisplayName(value)
        _uiState.update { it.copy(displayName = normalized, saveMessage = "以后我会称呼你为 $normalized") }
    }

    private fun executeGeneralModel(query: String, reason: String) {
        val workerUrl = embeddingSettings.getWorkerUrl()
        if (workerUrl.isBlank()) return message("AI Worker 尚未配置")
        viewModelScope.launch {
            val steps = listOf(AgentStepTrace(1, AgentAction.ANSWER_GENERAL.name, reason))
            _uiState.update { it.copy(isAnswering = true, activeToolName = "正在生成通用回答", aiAnswer = null, aiError = null, pendingUserMessage = query, retrievalQuery = query, retrievalTrace = emptyList(), toolTrace = emptyList(), agentTrace = steps, sentEvidenceCount = 0, sentProfileCount = 0, sentRecentMessageCount = 0) }
            runCatching { agentRepository.generalAnswer(workerUrl, workerAuthorization(), selectedModelId(), query) }
                .onSuccess { finishAgentAnswer(query, it, emptyList(), emptyList(), steps) }
                .onFailure { error -> _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, aiError = error.message ?: "通用模型回答失败") } }
        }
    }

    private fun executePersonalRag(query: String) {
        val state = _uiState.value
        val modelPath = embeddingSettings.getModelPath()
        val tokenizerPath = embeddingSettings.getTokenizerPath()
        if (!File(modelPath).isFile || !File(tokenizerPath).isFile) {
            _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null) }
            return message("请先在设置中导入本地 Embedding 模型")
        }
        if (state.embeddedChunkCount == 0) {
            _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null) }
            return message("请先在设置中生成片段向量")
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isAnswering = true, activeToolName = "正在检索个人知识", aiAnswer = null, aiError = null, pendingUserMessage = query, retrievalQuery = query, retrievalTrace = emptyList(), sentEvidenceCount = 0, sentProfileCount = 0, sentRecentMessageCount = 0) }
            runCatching { localEmbeddingRepository.semanticSearch(modelPath, tokenizerPath, query, RetrievalPolicy.RAW_LIMIT) }
                .onSuccess { results ->
                    val candidates = ChatRouter.removeConversationEchoes(query, RetrievalPolicy.candidates(results))
                    val directDecision = ChatRouter.afterRetrieval(query, candidates)
                    if (directDecision.route == ChatRoute.DIRECT_SEARCH) {
                        val hit = candidates.first()
                        val response = buildString {
                            append("我在本地知识库中找到了这条内容：\n\n").append(hit.content)
                            val source = listOf(hit.bookTitle, hit.chapterTitle).filter(String::isNotBlank).joinToString(" · ")
                            if (source.isNotBlank()) append("\n\n来源：").append(source)
                        }
                        updateRetrievalTrace(results, listOf(hit))
                        _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, aiAnswer = response, answerUncertainty = null, answerMode = "DIRECT", analysisResults = listOf(AnalysisHit(hit.layer, hit.status, hit.bookTitle, hit.chapterTitle, hit.content, hit.score))) }
                        launch { persistLocalResponse(query, response, hit) }
                        return@onSuccess
                    }
                    val workerUrl = embeddingSettings.getWorkerUrl()
                    if (workerUrl.isBlank()) {
                        val selected = RetrievalPolicy.fallbackSelection(candidates)
                        updateRetrievalTrace(results, selected)
                        _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, analysisResults = selected.map { hit -> AnalysisHit(hit.layer, hit.status, hit.bookTitle, hit.chapterTitle, hit.content, hit.score) }, saveMessage = if (selected.isEmpty()) "没有找到足够相关的内容" else null) }
                    } else {
                        runCatching {
                            val selected = profileRepository.rerank(workerUrl, query, candidates, workerAuthorization(), selectedModelId())
                            updateRetrievalTrace(results, selected)
                            selected to profileRepository.answer(workerUrl, query, selected, workerAuthorization(), selectedModelId())
                        }
                            .onSuccess { answer ->
                                val (selected, groundedAnswer) = answer
                                _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, aiAnswer = groundedAnswer.answer, answerUncertainty = groundedAnswer.uncertainty.takeIf(String::isNotBlank), answerMode = groundedAnswer.responseMode, analysisResults = selected.filter { hit -> hit.ownerType != "PROFILE" }.take(8).map { hit -> AnalysisHit(hit.layer, hit.status, hit.bookTitle, hit.chapterTitle, hit.content, hit.score) }) }
                                val now = System.currentTimeMillis()
                                val assistantMessageId = UUID.randomUUID().toString()
                                val selectedById = selected.associateBy { "${it.ownerType}:${it.ownerId}" }
                                val citations = groundedAnswer.citations.mapIndexedNotNull { index, citation -> selectedById[citation.citationId]?.let { hit ->
                                    MessageCitationEntity(assistantMessageId, citation.citationId, hit.ownerType, hit.ownerId, citation.reason, index, hit.bookTitle, hit.chapterTitle, hit.content)
                                } }
                                val sections = buildList {
                                    groundedAnswer.keyPoints.forEachIndexed { index, point -> add(MessageAnswerSectionEntity(assistantMessageId, "KEY_POINT", index, point.statement)) }
                                    groundedAnswer.counterEvidence.forEachIndexed { index, point -> add(MessageAnswerSectionEntity(assistantMessageId, "COUNTER_EVIDENCE", index, point.statement)) }
                                    add(MessageAnswerSectionEntity(assistantMessageId, "RESPONSE_MODE", 0, groundedAnswer.responseMode))
                                    if (groundedAnswer.uncertainty.isNotBlank()) add(MessageAnswerSectionEntity(assistantMessageId, "UNCERTAINTY", 0, groundedAnswer.uncertainty))
                                }
                                val sectionLinks = buildList {
                                    groundedAnswer.keyPoints.forEachIndexed { index, point -> point.citations.forEach { add(AnswerSectionCitationEntity(assistantMessageId, "KEY_POINT", index, it.citationId)) } }
                                    groundedAnswer.counterEvidence.forEachIndexed { index, point -> point.citations.forEach { add(AnswerSectionCitationEntity(assistantMessageId, "COUNTER_EVIDENCE", index, it.citationId)) } }
                                }
                                repository.saveConversationExchange(repository.currentConversationId(), UUID.randomUUID().toString(), query, assistantMessageId, groundedAnswer.answer, citations, sections, sectionLinks, now)
                                launch {
                                    runCatching { profileRepository.updateProfile(workerUrl, workerAuthorization(), selectedModelId()) }
                                    generateTimeline(force = true, notify = false)
                                    generateEmbeddings()
                                }
                            }
                            .onFailure { error ->
                                Log.e("XinchenAi", "DeepSeek answer failed", error)
                                _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, aiError = error.message ?: "未知错误", saveMessage = "AI回答失败：${error.message ?: "未知错误"}") }
                            }
                    }
                }
                .onFailure { error ->
                    Log.e("XinchenAi", "Local semantic retrieval failed", error)
                    _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, aiError = error.message ?: "未知错误", saveMessage = "语义检索失败：${error.message ?: "未知错误"}") }
                }
        }
    }

    private fun executeDynamicAgent(query: String) {
        val workerUrl = embeddingSettings.getWorkerUrl()
        if (workerUrl.isBlank()) {
            if (_uiState.value.aiContextBook != null) executeScopedBookSearchDirect(query) else executePersonalRag(query)
            return
        }
        viewModelScope.launch {
            val observations = mutableListOf<AgentObservation>()
            val toolTraces = mutableListOf<ToolTrace>()
            val agentTraces = mutableListOf<AgentStepTrace>()
            val executedCalls = mutableSetOf<String>()
            _uiState.update { it.copy(isAnswering = true, activeToolName = "正在规划下一步", aiAnswer = null, aiError = null, pendingUserMessage = query, retrievalQuery = query, retrievalTrace = emptyList(), toolTrace = emptyList(), agentTrace = emptyList(), sentEvidenceCount = 0, sentProfileCount = 0, sentRecentMessageCount = 0) }
            runCatching {
                repeat(3) { index ->
                    _uiState.update { it.copy(activeToolName = "正在规划第 ${index + 1} 步") }
                    val contextBook = _uiState.value.aiContextBook
                    val decision = agentRepository.nextStep(workerUrl, workerAuthorization(), selectedModelId(), query, observations, currentAgentBookContext())
                    agentTraces += AgentStepTrace(index + 1, decision.action.name, decision.reason, decision.toolId.ifBlank { null })
                    _uiState.update { it.copy(agentTrace = agentTraces.toList()) }
                    when (decision.action) {
                        AgentAction.CALL_TOOL -> {
                            val callQuery = decision.arguments["query"].orEmpty().ifBlank { query }
                            val callArguments = decision.arguments.toMutableMap().apply {
                                put("query", callQuery)
                                contextBook?.let { put("currentBookId", it.id); put("currentBookTitle", it.title) }
                            }
                            val signature = "${decision.toolId}:$callQuery:${callArguments["currentBookId"].orEmpty()}"
                            if (!executedCalls.add(signature)) {
                                val answer = agentRepository.finalAnswer(workerUrl, workerAuthorization(), selectedModelId(), query, observations)
                                finishAgentAnswer(query, answer, observations, toolTraces, agentTraces)
                                return@launch
                            }
                            val definition = com.xinchen.personallibrary.data.ToolRegistry.dynamicDefinitions.firstOrNull { it.id == decision.toolId }
                                ?: error("Planner 选择了不可执行的工具")
                            _uiState.update { it.copy(activeToolName = definition.name) }
                            val started = System.nanoTime()
                            val result = localToolExecutor.execute(com.xinchen.personallibrary.data.ToolCall(definition.id, callArguments))
                            val duration = (System.nanoTime() - started) / 1_000_000
                            observations += AgentObservation(result.toolId, result.content, result.evidence)
                            val resultSummary = if (result.toolId in setOf("search_book_context", "compare_books", "get_book_relations")) result.content.take(1_200) else result.content.lineSequence().firstOrNull().orEmpty().take(120)
                            toolTraces += ToolTrace(result.toolId, definition.name, decision.reason, resultSummary, duration, true)
                            _uiState.update { it.copy(toolTrace = toolTraces.toList()) }
                        }
                        AgentAction.USE_PERSONAL_RAG -> {
                            if (contextBook == null) {
                                _uiState.update { it.copy(agentTrace = agentTraces.toList(), toolTrace = toolTraces.toList()) }
                                executePersonalRag(query)
                                return@launch
                            }
                            val signature = "search_book_context:$query:${contextBook.id}"
                            if (!executedCalls.add(signature)) {
                                val answer = agentRepository.finalAnswer(workerUrl, workerAuthorization(), selectedModelId(), query, observations)
                                finishAgentAnswer(query, answer, observations, toolTraces, agentTraces)
                                return@launch
                            }
                            _uiState.update { it.copy(activeToolName = "书籍作用域检索") }
                            val started = System.nanoTime()
                            val result = executeScopedBookSearch(com.xinchen.personallibrary.data.ToolCall("search_book_context", mapOf("query" to query, "currentBookId" to contextBook.id, "currentBookTitle" to contextBook.title)))
                            val duration = (System.nanoTime() - started) / 1_000_000
                            observations += AgentObservation(result.toolId, result.content, result.evidence)
                            toolTraces += ToolTrace(result.toolId, "书籍作用域检索", decision.reason, result.content.take(1_200), duration, true)
                            _uiState.update { it.copy(toolTrace = toolTraces.toList()) }
                        }
                        AgentAction.ANSWER_GENERAL -> {
                            _uiState.update { it.copy(activeToolName = "正在生成通用回答") }
                            val answer = agentRepository.generalAnswer(workerUrl, workerAuthorization(), selectedModelId(), query)
                            finishAgentAnswer(query, answer, observations, toolTraces, agentTraces)
                            return@launch
                        }
                        AgentAction.ANSWER_FROM_TOOLS -> {
                            require(observations.isNotEmpty()) { "尚无工具结果可供整理" }
                            _uiState.update { it.copy(activeToolName = "正在整理工具结果") }
                            val answer = agentRepository.finalAnswer(workerUrl, workerAuthorization(), selectedModelId(), query, observations)
                            finishAgentAnswer(query, answer, observations, toolTraces, agentTraces)
                            return@launch
                        }
                        AgentAction.REFUSE -> {
                            val response = "这个请求无法在当前只读工具和安全边界内完成。"
                            persistLocalResponse(query, response)
                            _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, aiAnswer = response, answerUncertainty = null, answerMode = "REFUSAL", agentTrace = agentTraces.toList()) }
                            return@launch
                        }
                    }
                }
                if (observations.isNotEmpty()) {
                    val answer = agentRepository.finalAnswer(workerUrl, workerAuthorization(), selectedModelId(), query, observations)
                    finishAgentAnswer(query, answer, observations, toolTraces, agentTraces)
                } else error("Planner 未能在三步内完成任务")
            }.onFailure { error ->
                Log.e("XinchenAi", "Dynamic ReAct failed", error)
                _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, aiError = error.message ?: "动态工具调度失败", toolTrace = toolTraces, agentTrace = agentTraces) }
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
        persistStructuredAgentResponse(query, answer, evidence)
        _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, aiAnswer = answer.answer, answerUncertainty = answer.uncertainty.takeIf(String::isNotBlank), answerMode = answer.responseMode, aiError = null, toolTrace = tools, agentTrace = steps) }
        if (observations.isNotEmpty() && embeddingSettings.getWorkerUrl().isNotBlank()) generateTimeline(force = true, notify = false)
    }

    private fun executeToolPlan(query: String) {
        val plan = AgentPlanner.plan(query) ?: return
        viewModelScope.launch {
            val firstToolName = plan.calls.firstOrNull()?.let { com.xinchen.personallibrary.data.ToolRegistry.definition(it.toolId)?.name ?: it.toolId }
            _uiState.update { it.copy(isAnswering = true, activeToolName = firstToolName, aiAnswer = null, aiError = null, pendingUserMessage = query, retrievalQuery = query, retrievalTrace = emptyList(), toolTrace = emptyList(), agentTrace = emptyList(), sentEvidenceCount = 0, sentProfileCount = 0, sentRecentMessageCount = 0) }
            val traces = mutableListOf<ToolTrace>()
            val results = mutableListOf<ToolExecutionResult>()
            try {
                plan.calls.take(3).forEach { originalCall ->
                    val contextBook = _uiState.value.aiContextBook
                    val call = originalCall.copy(arguments = originalCall.arguments.toMutableMap().apply {
                        contextBook?.let { put("currentBookId", it.id); put("currentBookTitle", it.title) }
                    })
                    val started = System.nanoTime()
                    val result = executeAgentTool(call)
                    val duration = (System.nanoTime() - started) / 1_000_000
                    results += result
                    traces += ToolTrace(call.toolId, com.xinchen.personallibrary.data.ToolRegistry.definition(call.toolId)?.name ?: call.toolId, plan.reason, result.content.lineSequence().firstOrNull().orEmpty().take(120), duration, true)
                }
                val validation = ToolResultValidator.validate(plan, results)
                if (!validation.isValid) {
                    traces += ToolTrace(plan.calls.first().toolId, "结果契约校验", plan.reason, validation.reason, 0, false)
                    _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, toolTrace = traces) }
                    executeDynamicAgent(query)
                    return@launch
                }
                val evidence = results.flatMap { it.evidence }.distinctBy { it.ownerId }
                if (plan.useModelAfterTools) {
                    val workerUrl = embeddingSettings.getWorkerUrl().takeIf(String::isNotBlank) ?: error("AI Worker 尚未配置，无法整理这次工具结果")
                    _uiState.update { it.copy(activeToolName = "正在根据本地证据组织回答", toolTrace = traces) }
                    val observations = results.map { AgentObservation(it.toolId, it.content, it.evidence) }
                    val answer = agentRepository.finalAnswer(workerUrl, workerAuthorization(), selectedModelId(), query, observations)
                    finishAgentAnswer(
                        query,
                        answer,
                        observations,
                        traces,
                        listOf(AgentStepTrace(1, "DETERMINISTIC_TOOL", plan.reason, plan.calls.firstOrNull()?.toolId)),
                    )
                } else {
                    val response = results.joinToString("\n\n") { it.content }
                    persistToolResponse(query, response, evidence)
                    _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, aiAnswer = response, answerUncertainty = null, answerMode = "TOOL_RESULT", aiError = null, toolTrace = traces) }
                }
            } catch (error: Throwable) {
                traces += ToolTrace(plan.calls.firstOrNull()?.toolId.orEmpty(), "本地工具", plan.reason, error.message ?: "执行失败", 0, false)
                _uiState.update { it.copy(isAnswering = false, activeToolName = null, pendingUserMessage = null, aiError = error.message ?: "本地工具执行失败", toolTrace = traces) }
            }
        }
    }

    private suspend fun executeAgentTool(call: com.xinchen.personallibrary.data.ToolCall): ToolExecutionResult = when (call.toolId) {
        "sync_weread" -> {
            val key = apiKeyStore.getWeReadKey() ?: error("请先在设置中连接微信读书")
            val result = repository.syncWeRead(key)
            embeddingSettings.getWorkerUrl().takeIf(String::isNotBlank)?.let { workerUrl ->
                runCatching { profileRepository.updateProfile(workerUrl, workerAuthorization(), selectedModelId()) }
                runCatching { timelineRepository.generate(workerUrl, workerAuthorization(), true, selectedModelId()) }
            }
            ToolExecutionResult(call.toolId, "微信读书同步完成：${result.bookCount} 本书、${result.highlightCount} 条划线、${result.reflectionCount} 个想法。", changedState = true)
        }
        "update_long_term_profile" -> {
            val workerUrl = embeddingSettings.getWorkerUrl().takeIf(String::isNotBlank) ?: error("AI Worker 尚未配置")
            val count = profileRepository.updateProfile(workerUrl, workerAuthorization(), selectedModelId())
            ToolExecutionResult(call.toolId, if (count > 0) "长期画像已根据 $count 条新增或变化的个人证据更新。" else "长期画像已经是最新状态。", changedState = count > 0)
        }
        "generate_timeline" -> {
            val workerUrl = embeddingSettings.getWorkerUrl().takeIf(String::isNotBlank) ?: error("AI Worker 尚未配置")
            profileRepository.updateProfile(workerUrl, workerAuthorization(), selectedModelId())
            val result = timelineRepository.generate(workerUrl, workerAuthorization(), true, selectedModelId())
            _uiState.update { it.copy(timelineDarkLineNotice = result.darkLineNotice()) }
            ToolExecutionResult(call.toolId, result.timelineMessage(), changedState = result.monthlyPeriodsGenerated > 0 || result.darkLineEntries > 0)
        }
        "rebuild_embeddings" -> {
            val modelPath = embeddingSettings.getModelPath()
            val tokenizerPath = embeddingSettings.getTokenizerPath()
            require(File(modelPath).isFile && File(tokenizerPath).isFile) { "本地 Embedding 模型或分词器不可用" }
            var completed = 0
            localEmbeddingRepository.embedAll(modelPath, tokenizerPath) { completed = it }
            ToolExecutionResult(call.toolId, "本地语义检索向量已更新，共处理 $completed 个片段。", changedState = true)
        }
        "switch_ai_model" -> {
            val query = call.arguments["query"].orEmpty().lowercase()
            val model = AiModels.all.firstOrNull { item ->
                query.contains(item.id.lowercase()) || query.contains(item.displayName.lowercase()) ||
                    (item.id == "xiaomi" && query.contains("小米")) || (item.id == "openai" && query.contains("gpt"))
            } ?: error("没有识别到要切换的模型")
            embeddingSettings.saveAiModelId(model.id)
            _uiState.update { it.copy(selectedAiModelId = model.id) }
            ToolExecutionResult(call.toolId, "已切换到 ${model.displayName}。后续回答、画像和时间轴将使用该模型。", changedState = true)
        }
        else -> localToolExecutor.execute(call)
    }

    private suspend fun persistToolResponse(query: String, response: String, evidence: List<com.xinchen.personallibrary.data.ToolEvidence>) {
        val assistantId = UUID.randomUUID().toString()
        val citations = evidence.take(16).mapIndexed { index, item ->
            MessageCitationEntity(assistantId, "EVIDENCE:${item.ownerId}", "EVIDENCE", item.ownerId, "本地工具精确读取", index, item.bookTitle, item.chapterTitle, item.content)
        }
        repository.saveConversationExchange(repository.currentConversationId(), UUID.randomUUID().toString(), query, assistantId, response, citations)
        repository.rebuildAnalysisIndex()
        if (_uiState.value.hasLocalEmbeddingModel && _uiState.value.hasLocalTokenizer) generateEmbeddings()
    }

    private suspend fun persistStructuredAgentResponse(
        query: String,
        answer: com.xinchen.personallibrary.data.GroundedAnswer,
        evidence: List<ToolEvidence>,
    ) {
        val assistantId = UUID.randomUUID().toString()
        val evidenceById = evidence.associateBy { "EVIDENCE:${it.ownerId}" }
        val citations = answer.citations.mapIndexedNotNull { index, citation -> evidenceById[citation.citationId]?.let { item ->
            MessageCitationEntity(assistantId, citation.citationId, "EVIDENCE", item.ownerId, citation.reason, index, item.bookTitle, item.chapterTitle, item.content)
        } }
        val sections = buildList {
            answer.keyPoints.forEachIndexed { index, point -> add(MessageAnswerSectionEntity(assistantId, "KEY_POINT", index, point.statement)) }
            answer.counterEvidence.forEachIndexed { index, point -> add(MessageAnswerSectionEntity(assistantId, "COUNTER_EVIDENCE", index, point.statement)) }
            add(MessageAnswerSectionEntity(assistantId, "RESPONSE_MODE", 0, answer.responseMode))
            if (answer.uncertainty.isNotBlank()) add(MessageAnswerSectionEntity(assistantId, "UNCERTAINTY", 0, answer.uncertainty))
        }
        val links = buildList {
            answer.keyPoints.forEachIndexed { index, point -> point.citations.forEach { add(AnswerSectionCitationEntity(assistantId, "KEY_POINT", index, it.citationId)) } }
            answer.counterEvidence.forEachIndexed { index, point -> point.citations.forEach { add(AnswerSectionCitationEntity(assistantId, "COUNTER_EVIDENCE", index, it.citationId)) } }
        }
        repository.saveConversationExchange(repository.currentConversationId(), UUID.randomUUID().toString(), query, assistantId, answer.answer, citations, sections, links)
        repository.rebuildAnalysisIndex()
        if (_uiState.value.hasLocalEmbeddingModel && _uiState.value.hasLocalTokenizer) generateEmbeddings()
    }

    private suspend fun persistLocalResponse(query: String, response: String, hit: com.xinchen.personallibrary.data.LayeredSemanticHit? = null) {
        val assistantId = UUID.randomUUID().toString()
        val citations = hit?.let { item ->
            listOf(MessageCitationEntity(assistantId, "${item.ownerType}:${item.ownerId}", item.ownerType, item.ownerId, "本地高置信度直接命中", 0, item.bookTitle, item.chapterTitle, item.content))
        }.orEmpty()
        repository.saveConversationExchange(repository.currentConversationId(), UUID.randomUUID().toString(), query, assistantId, response, citations)
        repository.rebuildAnalysisIndex()
        if (_uiState.value.hasLocalEmbeddingModel && _uiState.value.hasLocalTokenizer) generateEmbeddings()
    }

    fun endConversation() {
        if (_uiState.value.isAnswering) return message("请等待当前回答完成")
        viewModelScope.launch {
            runCatching { repository.endConversation() }
                .onSuccess { summary ->
                    _uiState.update { it.copy(aiAnswer = null, aiError = null, retrievalTrace = emptyList(), toolTrace = emptyList(), saveMessage = if (summary == null) "当前没有需要沉淀的对话" else "本轮对话已沉淀到知识库") }
                    if (summary != null) {
                        val workerUrl = embeddingSettings.getWorkerUrl()
                        if (workerUrl.isNotBlank()) {
                            runCatching { profileRepository.updateProfile(workerUrl, workerAuthorization(), selectedModelId()) }
                                .onFailure { error -> Log.e("XinchenProfile", "Profile refresh after conversation failed", error) }
                            runCatching { timelineRepository.generate(workerUrl, workerAuthorization(), true, selectedModelId()) }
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

    fun refreshTimeline() = generateTimeline(force = true, notify = true)

    private fun generateTimeline(force: Boolean, notify: Boolean) {
        val workerUrl = embeddingSettings.getWorkerUrl()
        if (workerUrl.isBlank() || _uiState.value.isTimelineLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isTimelineLoading = true) }
            runCatching {
                profileRepository.updateProfile(workerUrl, workerAuthorization(), selectedModelId())
                timelineRepository.generate(workerUrl, workerAuthorization(), force, selectedModelId())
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
)
