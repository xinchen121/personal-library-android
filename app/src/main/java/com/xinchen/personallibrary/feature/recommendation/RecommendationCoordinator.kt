package com.xinchen.personallibrary.feature.recommendation

import com.xinchen.personallibrary.data.RecommendationCard
import com.xinchen.personallibrary.data.RecommendationExplanationRepository
import com.xinchen.personallibrary.data.RecommendationRepository

/** Coordinates ranking, optional AI explanation, and user feedback. */
class RecommendationCoordinator(
    private val recommendationRepository: RecommendationRepository,
    private val explanationRepository: RecommendationExplanationRepository,
) {
    suspend fun refreshAndExplain(
        workerUrl: String,
        authorization: String?,
        modelProvider: String,
        force: Boolean,
    ): List<RecommendationCard> {
        val cards = recommendationRepository.refreshHome(force)
        return explanationRepository.enrich(workerUrl, authorization, modelProvider, cards)
    }

    suspend fun recordFeedback(recommendationId: String, bookId: String, action: String) =
        recommendationRepository.recordFeedback(recommendationId, bookId, action)
}
