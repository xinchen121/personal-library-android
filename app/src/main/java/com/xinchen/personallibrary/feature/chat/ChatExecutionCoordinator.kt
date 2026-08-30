package com.xinchen.personallibrary.feature.chat

import com.xinchen.personallibrary.data.AgentAction
import com.xinchen.personallibrary.data.AgentBookContext
import com.xinchen.personallibrary.data.AgentObservation
import com.xinchen.personallibrary.data.AgentPlanner
import com.xinchen.personallibrary.data.AgentRepository
import com.xinchen.personallibrary.data.ChatRouter
import com.xinchen.personallibrary.data.GroundedAnswer
import com.xinchen.personallibrary.data.LayeredSemanticHit
import com.xinchen.personallibrary.data.LocalEmbeddingRepository
import com.xinchen.personallibrary.data.LocalToolExecutor
import com.xinchen.personallibrary.data.ProfileRepository
import com.xinchen.personallibrary.data.RetrievalPolicy
import com.xinchen.personallibrary.data.ToolCall
import com.xinchen.personallibrary.data.ToolExecutionResult
import com.xinchen.personallibrary.data.ToolRegistry
import com.xinchen.personallibrary.data.ToolResultValidator

/**
 * Executes bounded chat workflows without depending on Compose or ViewModel state.
 * The caller owns presentation-state mapping and durable conversation storage.
 */
class ChatExecutionCoordinator(
    private val localEmbeddings: LocalEmbeddingRepository,
    private val profileRepository: ProfileRepository,
    private val agentRepository: AgentRepository,
    private val localToolExecutor: LocalToolExecutor,
    private val scopedBookSearch: suspend (ToolCall) -> ToolExecutionResult,
) {
    suspend fun generalAnswer(request: ChatExecutionRequest, reason: String): GroundedAnswer =
        agentRepository.generalAnswer(request.workerUrl, request.authorization, request.modelProvider, request.query)

    suspend fun personalRag(request: ChatExecutionRequest): PersonalRagExecution {
        ChatExecutionReadiness.setupMessage(request.embeddingAssetsAvailable, request.embeddedChunkCount)
            ?.let { return PersonalRagExecution.SetupRequired(it) }

        val results = localEmbeddings.semanticSearch(
            request.modelPath,
            request.tokenizerPath,
            request.query,
            RetrievalPolicy.RAW_LIMIT,
        )
        val candidates = ChatRouter.removeConversationEchoes(request.query, RetrievalPolicy.candidates(results))
        if (ChatRouter.afterRetrieval(request.query, candidates).route == com.xinchen.personallibrary.data.ChatRoute.DIRECT_SEARCH) {
            return PersonalRagExecution.Direct(results, candidates.first())
        }
        if (request.workerUrl.isBlank()) {
            return PersonalRagExecution.Fallback(results, RetrievalPolicy.fallbackSelection(candidates))
        }
        val selected = profileRepository.rerank(
            request.workerUrl,
            request.query,
            candidates,
            request.authorization,
            request.modelProvider,
        )
        val answer = profileRepository.answer(
            request.workerUrl,
            request.query,
            selected,
            request.authorization,
            request.modelProvider,
        )
        return PersonalRagExecution.Grounded(results, selected, answer)
    }

    suspend fun dynamicAgent(
        request: ChatExecutionRequest,
        onProgress: (ChatProgress) -> Unit = {},
    ): DynamicAgentExecution {
        if (request.workerUrl.isBlank()) return DynamicAgentExecution.NeedsLocalSearch(request.currentBook != null)

        val observations = mutableListOf<AgentObservation>()
        val toolTraces = mutableListOf<ChatToolTrace>()
        val agentTraces = mutableListOf<ChatAgentStep>()
        val executedCalls = mutableSetOf<String>()
        repeat(MAX_AGENT_STEPS) { index ->
            onProgress(ChatProgress.Planning(index + 1))
            val decision = agentRepository.nextStep(
                request.workerUrl,
                request.authorization,
                request.modelProvider,
                request.query,
                observations,
                request.currentBook,
            )
            agentTraces += ChatAgentStep(index + 1, decision.action.name, decision.reason, decision.toolId.ifBlank { null })
            onProgress(ChatProgress.AgentTrace(agentTraces.toList()))
            when (decision.action) {
                AgentAction.CALL_TOOL -> {
                    val callQuery = decision.arguments["query"].orEmpty().ifBlank { request.query }
                    val arguments = decision.arguments.toMutableMap().apply {
                        put("query", callQuery)
                        request.currentBook?.let { put("currentBookId", it.id); put("currentBookTitle", it.title) }
                    }
                    val signature = "${decision.toolId}:$callQuery:${arguments["currentBookId"].orEmpty()}"
                    if (!executedCalls.add(signature)) return DynamicAgentExecution.Answer(
                        agentRepository.finalAnswer(request.workerUrl, request.authorization, request.modelProvider, request.query, observations),
                        observations,
                        toolTraces,
                        agentTraces,
                    )
                    val definition = ToolRegistry.dynamicDefinitions.firstOrNull { it.id == decision.toolId }
                        ?: error("Planner 选择了不可执行的工具")
                    onProgress(ChatProgress.ActiveTool(definition.name))
                    val started = System.nanoTime()
                    val result = localToolExecutor.execute(ToolCall(definition.id, arguments))
                    val elapsed = (System.nanoTime() - started) / 1_000_000
                    observations += AgentObservation(result.toolId, result.content, result.evidence)
                    val summary = if (result.toolId in CONTEXT_TOOL_IDS) result.content.take(1_200) else result.content.lineSequence().firstOrNull().orEmpty().take(120)
                    toolTraces += ChatToolTrace(result.toolId, definition.name, decision.reason, summary, elapsed, succeeded = true)
                    onProgress(ChatProgress.ToolTrace(toolTraces.toList()))
                }
                AgentAction.USE_PERSONAL_RAG -> {
                    val contextBook = request.currentBook ?: return DynamicAgentExecution.NeedsLocalSearch(false, toolTraces, agentTraces)
                    val signature = "search_book_context:${request.query}:${contextBook.id}"
                    if (!executedCalls.add(signature)) return DynamicAgentExecution.Answer(
                        agentRepository.finalAnswer(request.workerUrl, request.authorization, request.modelProvider, request.query, observations),
                        observations,
                        toolTraces,
                        agentTraces,
                    )
                    onProgress(ChatProgress.ActiveTool("书籍作用域检索"))
                    val started = System.nanoTime()
                    val result = scopedBookSearch(ToolCall("search_book_context", mapOf("query" to request.query, "currentBookId" to contextBook.id, "currentBookTitle" to contextBook.title)))
                    val elapsed = (System.nanoTime() - started) / 1_000_000
                    observations += AgentObservation(result.toolId, result.content, result.evidence)
                    toolTraces += ChatToolTrace(result.toolId, "书籍作用域检索", decision.reason, result.content.take(1_200), elapsed, succeeded = true)
                    onProgress(ChatProgress.ToolTrace(toolTraces.toList()))
                }
                AgentAction.ANSWER_GENERAL -> return DynamicAgentExecution.Answer(
                    agentRepository.generalAnswer(request.workerUrl, request.authorization, request.modelProvider, request.query), observations, toolTraces, agentTraces,
                )
                AgentAction.ANSWER_FROM_TOOLS -> {
                    require(observations.isNotEmpty()) { "尚无工具结果可供整理" }
                    return DynamicAgentExecution.Answer(
                        agentRepository.finalAnswer(request.workerUrl, request.authorization, request.modelProvider, request.query, observations), observations, toolTraces, agentTraces,
                    )
                }
                AgentAction.REFUSE -> return DynamicAgentExecution.Refusal(toolTraces, agentTraces)
            }
        }
        if (observations.isEmpty()) error("Planner 未能在三步内完成任务")
        return DynamicAgentExecution.Answer(
            agentRepository.finalAnswer(request.workerUrl, request.authorization, request.modelProvider, request.query, observations), observations, toolTraces, agentTraces,
        )
    }

    suspend fun deterministicTools(
        request: ChatExecutionRequest,
        executeFeatureTool: suspend (ToolCall) -> ToolExecutionResult,
    ): DeterministicToolExecution? {
        val plan = AgentPlanner.plan(request.query) ?: return null
        val traces = mutableListOf<ChatToolTrace>()
        val results = mutableListOf<ToolExecutionResult>()
        plan.calls.take(MAX_AGENT_STEPS).forEach { originalCall ->
            val call = originalCall.copy(arguments = originalCall.arguments.toMutableMap().apply {
                request.currentBook?.let { put("currentBookId", it.id); put("currentBookTitle", it.title) }
            })
            val started = System.nanoTime()
            val result = executeFeatureTool(call)
            val elapsed = (System.nanoTime() - started) / 1_000_000
            results += result
            traces += ChatToolTrace(call.toolId, ToolRegistry.definition(call.toolId)?.name ?: call.toolId, plan.reason, result.content.lineSequence().firstOrNull().orEmpty().take(120), elapsed, succeeded = true)
        }
        val validation = ToolResultValidator.validate(plan, results)
        if (!validation.isValid) {
            traces += ChatToolTrace(plan.calls.first().toolId, "结果契约校验", plan.reason, validation.reason, 0, succeeded = false)
            return DeterministicToolExecution.Invalid(traces)
        }
        val evidence = results.flatMap { it.evidence }.distinctBy { it.ownerId }
        return if (plan.useModelAfterTools) {
            require(request.workerUrl.isNotBlank()) { "请先在设置中填写当前模型的 API Key，才能整理这次工具结果" }
            val observations = results.map { AgentObservation(it.toolId, it.content, it.evidence) }
            // 工具已取回个人证据；模型综合失败时回退展示本地原始结果，而不是把整次回答作废
            val answer = runCatching {
                agentRepository.finalAnswer(request.workerUrl, request.authorization, request.modelProvider, request.query, observations)
            }.getOrElse { failure ->
                traces += ChatToolTrace(plan.calls.first().toolId, "模型综合", plan.reason, "综合失败，已回退本地原始结果：${failure.message ?: "未知错误"}", 0, succeeded = false)
                return DeterministicToolExecution.Direct(results.joinToString("\n\n") { it.content }, evidence, traces)
            }
            DeterministicToolExecution.Grounded(answer, observations, traces)
        } else {
            DeterministicToolExecution.Direct(results.joinToString("\n\n") { it.content }, evidence, traces)
        }
    }

    private companion object {
        const val MAX_AGENT_STEPS = 3
        val CONTEXT_TOOL_IDS = setOf("search_book_context", "compare_books", "get_book_relations")
    }
}

data class ChatExecutionRequest(
    val query: String,
    val workerUrl: String,
    val authorization: String?,
    val modelProvider: String,
    val modelPath: String,
    val tokenizerPath: String,
    val embeddedChunkCount: Int,
    val embeddingAssetsAvailable: Boolean,
    val currentBook: AgentBookContext?,
)

data class ChatToolTrace(val toolId: String, val name: String, val reason: String, val resultSummary: String, val durationMs: Long, val succeeded: Boolean)
data class ChatAgentStep(val step: Int, val action: String, val reason: String, val toolId: String? = null)

sealed interface ChatProgress {
    data class Planning(val step: Int) : ChatProgress
    data class ActiveTool(val name: String) : ChatProgress
    data class ToolTrace(val items: List<ChatToolTrace>) : ChatProgress
    data class AgentTrace(val items: List<ChatAgentStep>) : ChatProgress
}

sealed interface PersonalRagExecution {
    data class SetupRequired(val message: String) : PersonalRagExecution
    data class Direct(val retrieved: List<LayeredSemanticHit>, val hit: LayeredSemanticHit) : PersonalRagExecution
    data class Fallback(val retrieved: List<LayeredSemanticHit>, val selected: List<LayeredSemanticHit>) : PersonalRagExecution
    data class Grounded(val retrieved: List<LayeredSemanticHit>, val selected: List<LayeredSemanticHit>, val answer: GroundedAnswer) : PersonalRagExecution
}

sealed interface DynamicAgentExecution {
    data class NeedsLocalSearch(val useScopedBookSearch: Boolean, val tools: List<ChatToolTrace> = emptyList(), val steps: List<ChatAgentStep> = emptyList()) : DynamicAgentExecution
    data class Answer(val answer: GroundedAnswer, val observations: List<AgentObservation>, val tools: List<ChatToolTrace>, val steps: List<ChatAgentStep>) : DynamicAgentExecution
    data class Refusal(val tools: List<ChatToolTrace>, val steps: List<ChatAgentStep>) : DynamicAgentExecution
}

sealed interface DeterministicToolExecution {
    data class Invalid(val traces: List<ChatToolTrace>) : DeterministicToolExecution
    data class Grounded(val answer: GroundedAnswer, val observations: List<AgentObservation>, val traces: List<ChatToolTrace>) : DeterministicToolExecution
    data class Direct(val response: String, val evidence: List<com.xinchen.personallibrary.data.ToolEvidence>, val traces: List<ChatToolTrace>) : DeterministicToolExecution
}

internal object ChatExecutionReadiness {
    fun setupMessage(embeddingAssetsAvailable: Boolean, embeddedChunkCount: Int): String? = when {
        !embeddingAssetsAvailable -> "请先在设置中导入本地 Embedding 模型"
        embeddedChunkCount == 0 -> "请先在设置中生成片段向量"
        else -> null
    }
}
