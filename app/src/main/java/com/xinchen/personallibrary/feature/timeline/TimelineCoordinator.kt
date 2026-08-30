package com.xinchen.personallibrary.feature.timeline

import com.xinchen.personallibrary.data.ProfileRepository
import com.xinchen.personallibrary.data.TimelineGenerationResult
import com.xinchen.personallibrary.data.TimelineRepository

/** Keeps profile refresh and timeline generation in one business transaction. */
class TimelineCoordinator(
    private val profileRepository: ProfileRepository,
    private val timelineRepository: TimelineRepository,
) {
    suspend fun generate(
        workerUrl: String,
        authorization: String?,
        force: Boolean,
        modelProvider: String,
    ): TimelineGenerationResult {
        profileRepository.updateProfile(workerUrl, authorization, modelProvider)
        return timelineRepository.generate(workerUrl, authorization, force, modelProvider)
    }
}
