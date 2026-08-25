package com.xinchen.personallibrary.data

object PersonalizationReadiness {
    const val REQUIRED_MESSAGE = "请先建立思想时间轴，再使用个性化分析与推荐。"

    fun isReady(hasTimeline: Boolean, hasNarrativeProfile: Boolean): Boolean =
        hasTimeline && hasNarrativeProfile

    fun requiresTimeline(
        route: ChatRoute,
        toolId: String?,
        hasBookContext: Boolean,
    ): Boolean {
        if (hasBookContext || route in setOf(ChatRoute.TEMPLATE, ChatRoute.GENERAL_MODEL)) return false
        if (route == ChatRoute.TOOL) {
            return toolId in setOf(
                "get_long_term_profile",
                "get_timeline",
                "recommend_books",
                "explain_recommendation",
            )
        }
        return route in setOf(ChatRoute.AGENT, ChatRoute.RAG)
    }
}
