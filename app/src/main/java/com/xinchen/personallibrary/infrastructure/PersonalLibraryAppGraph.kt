package com.xinchen.personallibrary.infrastructure

import android.app.Application
import com.xinchen.personallibrary.data.AgentRepository
import com.xinchen.personallibrary.data.BookContextSearchRepository
import com.xinchen.personallibrary.data.BookRelationRepository
import com.xinchen.personallibrary.data.CitationRepository
import com.xinchen.personallibrary.data.EmbeddedModelInstaller
import com.xinchen.personallibrary.data.EmbeddingSettingsStore
import com.xinchen.personallibrary.data.LibraryRepository
import com.xinchen.personallibrary.data.LocalEmbeddingRepository
import com.xinchen.personallibrary.data.LocalToolExecutor
import com.xinchen.personallibrary.data.ProfileRepository
import com.xinchen.personallibrary.data.RecommendationExplanationRepository
import com.xinchen.personallibrary.data.RecommendationRepository
import com.xinchen.personallibrary.data.TimelineRepository
import com.xinchen.personallibrary.data.ViewpointEvolutionRepository
import com.xinchen.personallibrary.data.UserSettingsStore
import com.xinchen.personallibrary.infrastructure.local.AppDatabase
import com.xinchen.personallibrary.infrastructure.ai.AiGateway
import com.xinchen.personallibrary.infrastructure.weread.WeReadGateway
import com.xinchen.personallibrary.infrastructure.security.ApiKeyStore
import com.xinchen.personallibrary.feature.chat.ChatCoordinator
import com.xinchen.personallibrary.feature.chat.ChatExecutionCoordinator
import com.xinchen.personallibrary.feature.chat.ChatHistoryRepository
import com.xinchen.personallibrary.feature.chat.ChatToolFacade
import com.xinchen.personallibrary.feature.library.LibraryCoordinator
import com.xinchen.personallibrary.feature.recommendation.RecommendationCoordinator
import com.xinchen.personallibrary.feature.timeline.TimelineCoordinator

/**
 * The app's manual composition root. It centralizes concrete Android, Room,
 * gateway, repository, and feature wiring without introducing a DI framework.
 */
class PersonalLibraryAppGraph(
    application: Application,
    scopedBookSearch: suspend (com.xinchen.personallibrary.data.ToolCall) -> com.xinchen.personallibrary.data.ToolExecutionResult,
) {
    val dao = AppDatabase.get(application).libraryDao()
    val apiKeyStore = ApiKeyStore(application)
    val aiGateway = AiGateway.create(apiKeyStore::getAiProviderKey)
    val embeddingSettings = EmbeddingSettingsStore(application)
    val embeddedModelInstaller = EmbeddedModelInstaller(application)
    val userSettings = UserSettingsStore(application)

    val libraryRepository = LibraryRepository(dao, WeReadGateway.create())
    val localEmbeddingRepository = LocalEmbeddingRepository(dao)
    val profileRepository = ProfileRepository(dao, aiGateway)
    val agentRepository = AgentRepository(aiGateway)
    val citationRepository = CitationRepository(dao)
    val timelineRepository = TimelineRepository(dao, aiGateway)
    val viewpointEvolutionRepository = ViewpointEvolutionRepository(dao)
    val bookContextSearchRepository = BookContextSearchRepository(dao, localEmbeddingRepository)
    val localToolExecutor = LocalToolExecutor(dao, scopedBookSearch)
    val recommendationRepository = RecommendationRepository(dao)
    val recommendationExplanationRepository = RecommendationExplanationRepository(dao, aiGateway)
    val bookRelationRepository = BookRelationRepository(dao)

    val libraryCoordinator = LibraryCoordinator(libraryRepository, localEmbeddingRepository, apiKeyStore, embeddingSettings)
    val timelineCoordinator = TimelineCoordinator(profileRepository, timelineRepository)
    val recommendationCoordinator = RecommendationCoordinator(recommendationRepository, recommendationExplanationRepository)
    val chatCoordinator = ChatCoordinator()
    val chatHistoryRepository = ChatHistoryRepository(libraryRepository)
    val chatExecutionCoordinator = ChatExecutionCoordinator(
        localEmbeddingRepository,
        profileRepository,
        agentRepository,
        localToolExecutor,
        scopedBookSearch,
    )
    val chatToolFacade = ChatToolFacade(
        libraryCoordinator,
        timelineCoordinator,
        profileRepository,
        localToolExecutor,
        embeddingSettings,
    )
}
