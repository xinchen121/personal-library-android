package com.xinchen.personallibrary

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.xinchen.personallibrary.infrastructure.ai.AiGateway
import com.xinchen.personallibrary.data.AiModels
import com.xinchen.personallibrary.feature.chat.ChatCommand
import com.xinchen.personallibrary.feature.chat.ChatCoordinator
import com.xinchen.personallibrary.feature.chat.ChatExecutionCoordinator
import com.xinchen.personallibrary.feature.chat.ChatExecutionRequest
import com.xinchen.personallibrary.feature.chat.ChatRequest
import com.xinchen.personallibrary.feature.chat.DeterministicToolExecution
import com.xinchen.personallibrary.feature.chat.DynamicAgentExecution
import com.xinchen.personallibrary.feature.chat.PersonalRagExecution
import com.xinchen.personallibrary.infrastructure.PersonalLibraryAppGraph
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith

/**
 * EVALS 20 题跑分器：读取 eval-baseline.json，逐题走真实路由与真实模型，
 * 输出每题的路由、发送证据来源与回答到外部存储 JSON，供 RUNBOOK.md 打分。
 *
 * 运行方式（不要用 gradle connectedAndroidTest——它会卸载应用清掉 Key）：
 *   adb install 两个 apk 后
 *   adb shell am instrument -w -e class com.xinchen.personallibrary.EvalRunnerInstrumentedTest \
 *     com.xinchen.personallibrary.testsandbox/androidx.test.runner.AndroidJUnitRunner
 * 然后从 /sdcard/Android/data/<pkg>/files/eval-results-<ts>.json 拉取结果。
 */
@RunWith(AndroidJUnit4::class)
class EvalRunnerInstrumentedTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val testContext = InstrumentationRegistry.getInstrumentation().context
    private lateinit var graph: PersonalLibraryAppGraph

    private data class BaselineQuestion(val id: String, val question: String, val expectedRoute: String)

    private fun loadBaseline(): List<BaselineQuestion> {
        val text = testContext.assets.open("eval-baseline.json").bufferedReader().use { it.readText() }
        val array = JSONObject(text).getJSONArray("questions")
        return (0 until array.length()).map { i ->
            val item = array.getJSONObject(i)
            BaselineQuestion(item.getString("id"), item.getString("question"), item.getString("expectedRoute"))
        }
    }

    @Test
    fun runBaseline() = runBlocking {
        graph = PersonalLibraryAppGraph(app, { call -> graph.localToolExecutor.execute(call) })
        // 只评路由维度时可用 -e readinessOverride true 跳过时间轴/画像就绪门槛（无 Key 环境下无法重生时间轴）
        val readinessOverride = InstrumentationRegistry.getArguments().getString("readinessOverride") == "true"
        val questions = loadBaseline()
        val provider = AiModels.DEFAULT_ID
        val hasKey = graph.apiKeyStore.hasAiProviderKey(provider)
        val workerUrl = if (hasKey) AiGateway.DIRECT_BASE_URL else ""
        val modelPath = graph.embeddingSettings.getModelPath().orEmpty()
        val tokenizerPath = graph.embeddingSettings.getTokenizerPath().orEmpty()
        val embeddedCount = graph.localEmbeddingRepository.embeddedChunkCount.first()
        val hasTimeline = graph.dao.getTimelinePeriodCount() > 0
        val narrativeReady = graph.profileRepository.claims.first().any { it.id == com.xinchen.personallibrary.data.ProfileRepository.NARRATIVE_ID && it.status != "REJECTED" }
        val displayName = graph.userSettings.getDisplayName()
        val coordinator = ChatExecutionCoordinator(graph.localEmbeddingRepository, graph.profileRepository, graph.agentRepository, graph.localToolExecutor, { call -> graph.localToolExecutor.execute(call) })
        val results = JSONArray()
        for (q in questions) {
            val record = JSONObject()
            record.put("id", q.id)
            record.put("question", q.question)
            record.put("expectedRoute", q.expectedRoute)
            val startedAt = System.currentTimeMillis()
            try {
                val command = ChatCoordinator().prepare(ChatRequest(q.question, displayName, (hasTimeline && narrativeReady) || readinessOverride, false))
                val req = ChatExecutionRequest(q.question, workerUrl, null, provider, modelPath, tokenizerPath, embeddedCount, modelPath.isNotBlank(), null)
                when (command) {
                    is ChatCommand.PersonalizationRequired -> { record.put("actualRoute", "BLOCKED_READINESS"); record.put("answer", command.message) }
                    is ChatCommand.Template -> { record.put("actualRoute", "TEMPLATE"); record.put("answer", command.response) }
                    is ChatCommand.GeneralModel -> {
                        record.put("actualRoute", "GENERAL_MODEL")
                        val answer = coordinator.generalAnswer(req, command.reason)
                        record.put("answer", answer.answer)
                    }
                    ChatCommand.DeterministicTool -> {
                        record.put("actualRoute", "TOOL")
                        when (val result = coordinator.deterministicTools(req) { call -> graphToolExecutor(graph, call) }) {
                            null -> { record.put("answer", "TOOL_PLAN_NULL"); record.put("sentEvidenceSources", JSONArray()) }
                            is DeterministicToolExecution.Direct -> { record.put("answer", result.response); record.put("sentEvidenceSources", sources(result.evidence.map { it.scope.ifBlank { it.bookTitle } })) }
                            is DeterministicToolExecution.Invalid -> record.put("answer", "INVALID:" + result.traces.joinToString { it.resultSummary })
                            is DeterministicToolExecution.Grounded -> { record.put("answer", result.answer.answer); record.put("sentEvidenceSources", sources(result.observations.flatMap { it.evidence }.map { it.scope.ifBlank { it.bookTitle } })) }
                        }
                    }
                    ChatCommand.DynamicAgent -> {
                        when (val result = coordinator.dynamicAgent(req) { }) {
                            is DynamicAgentExecution.Answer -> { record.put("actualRoute", "AGENT"); record.put("answer", result.answer.answer); record.put("sentEvidenceSources", sources(result.observations.flatMap { it.evidence }.map { it.scope.ifBlank { it.bookTitle } })) }
                            is DynamicAgentExecution.Refusal -> { record.put("actualRoute", "AGENT_REFUSAL"); record.put("answer", "REFUSED_WITHIN_TOOL_BOUNDARY") }
                            is DynamicAgentExecution.NeedsLocalSearch -> { record.put("actualRoute", "AGENT_RAG"); ragRecord(record, coordinator.personalRag(req)) }
                        }
                    }
                    ChatCommand.PersonalRag -> { record.put("actualRoute", "RAG"); ragRecord(record, coordinator.personalRag(req)) }
                }
            } catch (t: Throwable) {
                // 路由判定发生在执行之前：已记录的路由不能被执行期异常（如无 Key）覆盖
                if (!record.has("actualRoute")) record.put("actualRoute", "ERROR")
                if (!record.has("answer")) record.put("answer", t.javaClass.simpleName + ": " + t.message)
            }
            record.put("elapsedMs", System.currentTimeMillis() - startedAt)
            results.put(record)
        }
        val out = File(app.getExternalFilesDir(null), "eval-results-${System.currentTimeMillis()}.json")
        out.writeText(JSONObject().put("provider", provider).put("hasKey", hasKey).put("readinessOverride", readinessOverride).put("results", results).toString(1))
    }

    private suspend fun graphToolExecutor(graph: PersonalLibraryAppGraph, call: com.xinchen.personallibrary.data.ToolCall) = graph.localToolExecutor.execute(call)

    private fun ragRecord(record: JSONObject, rag: PersonalRagExecution) {
        when (rag) {
            is PersonalRagExecution.Grounded -> {
                record.put("answer", rag.answer.answer)
                record.put("sentEvidenceSources", sources(rag.selected.map { it.layer }))
                record.put("retrievedCount", rag.retrieved.size)
            }
            is PersonalRagExecution.Fallback -> {
                record.put("answer", "FALLBACK_DIRECT")
                record.put("sentEvidenceSources", sources(rag.selected.map { it.layer }))
            }
            is PersonalRagExecution.Direct -> {
                record.put("answer", "BOOK_SCOPE_DIRECT")
                record.put("sentEvidenceSources", sources(listOf(rag.hit.layer)))
            }
            is PersonalRagExecution.SetupRequired -> record.put("answer", "SETUP_REQUIRED:" + rag.message)
        }
    }

    private fun sources(list: List<String>): JSONArray = JSONArray(list.filter(String::isNotBlank).groupingBy { it }.eachCount().map { "${it.key}:${it.value}" })
}
