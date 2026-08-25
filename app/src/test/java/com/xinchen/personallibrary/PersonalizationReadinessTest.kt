package com.xinchen.personallibrary

import com.xinchen.personallibrary.data.ChatRoute
import com.xinchen.personallibrary.data.PersonalizationReadiness
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalizationReadinessTest {
    @Test
    fun timelineAndNarrativeAreBothRequired() {
        assertFalse(PersonalizationReadiness.isReady(hasTimeline = false, hasNarrativeProfile = true))
        assertFalse(PersonalizationReadiness.isReady(hasTimeline = true, hasNarrativeProfile = false))
        assertTrue(PersonalizationReadiness.isReady(hasTimeline = true, hasNarrativeProfile = true))
    }

    @Test
    fun blocksPersonalAnalysisButKeepsGeneralBookAndGenerationRoutesAvailable() {
        assertTrue(PersonalizationReadiness.requiresTimeline(ChatRoute.AGENT, null, hasBookContext = false))
        assertTrue(PersonalizationReadiness.requiresTimeline(ChatRoute.TOOL, "recommend_books", hasBookContext = false))
        assertFalse(PersonalizationReadiness.requiresTimeline(ChatRoute.GENERAL_MODEL, null, hasBookContext = false))
        assertFalse(PersonalizationReadiness.requiresTimeline(ChatRoute.AGENT, null, hasBookContext = true))
        assertFalse(PersonalizationReadiness.requiresTimeline(ChatRoute.TOOL, "generate_timeline", hasBookContext = false))
        assertFalse(PersonalizationReadiness.requiresTimeline(ChatRoute.TOOL, "library_stats", hasBookContext = false))
    }
}
