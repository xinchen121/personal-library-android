package com.xinchen.personallibrary.feature.chat

import com.xinchen.personallibrary.data.AiModels
import com.xinchen.personallibrary.data.EmbeddingSettingsStore
import com.xinchen.personallibrary.data.LocalToolExecutor
import com.xinchen.personallibrary.data.ProfileRepository
import com.xinchen.personallibrary.data.TimelineGenerationResult
import com.xinchen.personallibrary.data.ToolCall
import com.xinchen.personallibrary.data.ToolExecutionResult
import com.xinchen.personallibrary.feature.library.LibraryCoordinator
import com.xinchen.personallibrary.feature.timeline.TimelineCoordinator

/** Executes deterministic feature tools and returns UI-relevant side effects as data. */
class ChatToolFacade(
    private val libraryCoordinator: LibraryCoordinator,
    private val timelineCoordinator: TimelineCoordinator,
    private val profileRepository: ProfileRepository,
    private val localToolExecutor: LocalToolExecutor,
    private val embeddingSettings: EmbeddingSettingsStore,
) {
    suspend fun execute(call: ToolCall, request: ChatExecutionRequest): ChatToolOutcome = when (call.toolId) {
        "sync_weread" -> {
            val result = libraryCoordinator.syncWeRead()
            request.workerUrl.takeIf(String::isNotBlank)?.let { workerUrl ->
                runCatching { timelineCoordinator.generate(workerUrl, request.authorization, true, request.modelProvider) }
            }
            ChatToolOutcome(ToolExecutionResult(call.toolId, "微信读书同步完成：${result.bookCount} 本书、${result.highlightCount} 条划线、${result.reflectionCount} 个想法。", changedState = true))
        }
        "update_long_term_profile" -> {
            require(request.workerUrl.isNotBlank()) { "请先在设置中填写当前模型的 API Key" }
            val count = profileRepository.updateProfile(request.workerUrl, request.authorization, request.modelProvider)
            ChatToolOutcome(ToolExecutionResult(call.toolId, if (count > 0) "长期画像已根据 $count 条新增或变化的个人证据更新。" else "长期画像已经是最新状态。", changedState = count > 0))
        }
        "generate_timeline" -> {
            require(request.workerUrl.isNotBlank()) { "请先在设置中填写当前模型的 API Key" }
            val generated = timelineCoordinator.generate(request.workerUrl, request.authorization, true, request.modelProvider)
            ChatToolOutcome(
                ToolExecutionResult(call.toolId, generated.userMessage(), changedState = generated.monthlyPeriodsGenerated > 0 || generated.darkLineEntries > 0),
                timelineGeneration = generated,
            )
        }
        "rebuild_embeddings" -> {
            var completed = 0
            libraryCoordinator.rebuildEmbeddings { completed = it }
            ChatToolOutcome(ToolExecutionResult(call.toolId, "本地语义检索向量已更新，共处理 $completed 个片段。", changedState = true))
        }
        "switch_ai_model" -> {
            val model = ChatToolModelSelection.find(call.arguments["query"].orEmpty()) ?: error("没有识别到要切换的模型")
            embeddingSettings.saveAiModelId(model.id)
            ChatToolOutcome(
                ToolExecutionResult(call.toolId, "已切换到 ${model.displayName}。后续回答、画像和时间轴将使用该模型。", changedState = true),
                selectedModelId = model.id,
            )
        }
        else -> ChatToolOutcome(localToolExecutor.execute(call))
    }
}

data class ChatToolOutcome(
    val result: ToolExecutionResult,
    val selectedModelId: String? = null,
    val timelineGeneration: TimelineGenerationResult? = null,
)

internal object ChatToolModelSelection {
    fun find(query: String) = AiModels.all.firstOrNull { item ->
        val normalized = query.lowercase()
        normalized.contains(item.id.lowercase()) || normalized.contains(item.displayName.lowercase()) ||
            (item.id == "xiaomi" && normalized.contains("小米")) || (item.id == "openai" && normalized.contains("gpt"))
    }
}

private fun TimelineGenerationResult.userMessage(): String = when (darkLineStatus) {
    com.xinchen.personallibrary.data.DarkLineGenerationStatus.UNSUPPORTED -> "月度小传已更新，但细流长廊服务尚未上线。"
    com.xinchen.personallibrary.data.DarkLineGenerationStatus.AVAILABLE_WITH_REJECTIONS -> "时间轴已更新：保留 $darkLineEntries 条暗线，安全拦截 $darkLineEntriesRejected 条违规内容。"
    com.xinchen.personallibrary.data.DarkLineGenerationStatus.REJECTED_UNSAFE_OUTPUT -> "暗线输出未通过证据校验，已安全拦截，请重新生成。"
    com.xinchen.personallibrary.data.DarkLineGenerationStatus.INSUFFICIENT_EVIDENCE -> "时间轴已更新；当前证据暂未形成暗线条目。"
    com.xinchen.personallibrary.data.DarkLineGenerationStatus.NO_EVIDENCE -> "没有可用于更新时间轴的个人记录。"
    com.xinchen.personallibrary.data.DarkLineGenerationStatus.ALREADY_CURRENT -> "思想时间轴已经是最新状态，共 $darkLineEntries 条暗线记录。"
    com.xinchen.personallibrary.data.DarkLineGenerationStatus.AVAILABLE -> "思想时间轴已更新：$monthlyPeriodsGenerated 个月度小传，$darkLineEntries 条暗线记录。"
}
