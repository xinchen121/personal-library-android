package com.xinchen.personallibrary.feature.chat

import com.xinchen.personallibrary.data.ChatRoute
import com.xinchen.personallibrary.data.ChatRouter
import com.xinchen.personallibrary.data.GreetingTemplatePool
import com.xinchen.personallibrary.data.PersonalizationReadiness

/**
 * Owns the stable chat entry policy. Execution remains with the presentation
 * adapter so Compose-specific state is not pulled into the feature layer.
 */
class ChatCoordinator {
    fun prepare(request: ChatRequest): ChatCommand {
        val decision = ChatRouter.decide(request.query)
        if (
            !request.personalizationReady &&
            PersonalizationReadiness.requiresTimeline(decision.route, decision.toolId, request.hasBookContext)
        ) {
            return ChatCommand.PersonalizationRequired(PersonalizationReadiness.REQUIRED_MESSAGE)
        }
        return when (decision.route) {
            ChatRoute.TEMPLATE -> ChatCommand.Template(GreetingTemplatePool.render(request.displayName))
            ChatRoute.TOOL -> ChatCommand.DeterministicTool
            ChatRoute.GENERAL_MODEL -> ChatCommand.GeneralModel(decision.reason)
            ChatRoute.AGENT -> ChatCommand.DynamicAgent
            ChatRoute.RAG, ChatRoute.DIRECT_SEARCH -> ChatCommand.PersonalRag
        }
    }
}

data class ChatRequest(
    val query: String,
    val displayName: String,
    val personalizationReady: Boolean,
    val hasBookContext: Boolean,
)

sealed interface ChatCommand {
    data class Template(val response: String) : ChatCommand
    data class GeneralModel(val reason: String) : ChatCommand
    data class PersonalizationRequired(val message: String) : ChatCommand
    data object DeterministicTool : ChatCommand
    data object DynamicAgent : ChatCommand
    data object PersonalRag : ChatCommand
}
