package com.xinchen.personallibrary.data

import com.xinchen.personallibrary.infrastructure.ai.AiGateway
import org.json.JSONArray
import org.json.JSONObject

enum class AgentAction { CALL_TOOL, USE_PERSONAL_RAG, ANSWER_GENERAL, ANSWER_FROM_TOOLS, REFUSE }

data class AgentDecision(
    val action: AgentAction,
    val toolId: String = "",
    val arguments: Map<String, String> = emptyMap(),
    val reason: String = "",
)

data class AgentObservation(
    val toolId: String,
    val content: String,
    val evidence: List<ToolEvidence> = emptyList(),
)

data class AgentRelatedBookContext(val id: String, val title: String, val relationType: String)
data class AgentBookContext(
    val id: String,
    val title: String,
    val author: String,
    val category: String,
    val intro: String,
    val relatedBooks: List<AgentRelatedBookContext>,
)

class AgentRepository(private val gateway: AiGateway) {
    suspend fun nextStep(
        workerUrl: String,
        authorization: String?,
        modelProvider: String,
        query: String,
        observations: List<AgentObservation>,
        bookContext: AgentBookContext? = null,
    ): AgentDecision {
        val payload = JSONObject()
            .put("modelProvider", modelProvider)
            .put("query", query)
            .put("tools", JSONArray(ToolRegistry.dynamicDefinitions.map { definition ->
                JSONObject().put("id", definition.id).put("name", definition.name)
                    .put("description", definition.description).put("risk", definition.risk.name)
                    .put("intent", definition.intent.name).put("resultKind", definition.resultKind.name)
                    .put("answerPolicy", definition.answerPolicy.name)
            }))
            .put("observations", observationsJson(observations))
            .put("pageContext", JSONObject().apply {
                bookContext?.let { book ->
                    put("currentBookId", book.id)
                    put("currentBookTitle", book.title)
                    put("author", book.author)
                    put("category", book.category)
                    put("intro", book.intro.take(1_200))
                    put("relatedBooks", JSONArray(book.relatedBooks.take(3).map { related ->
                        JSONObject().put("id", related.id).put("title", related.title).put("relationType", related.relationType)
                    }))
                }
            })
        val response = postJson(workerUrl.trimEnd('/') + "/v1/agent/step", authorization, payload)
        val action = runCatching { AgentAction.valueOf(response.optString("action")) }.getOrDefault(AgentAction.USE_PERSONAL_RAG)
        val toolId = response.optString("toolId")
        val safeAction = if (action == AgentAction.CALL_TOOL && ToolRegistry.dynamicDefinitions.none { it.id == toolId }) AgentAction.USE_PERSONAL_RAG else action
        val argsObject = response.optJSONObject("arguments") ?: JSONObject()
        val args = argsObject.keys().asSequence().associateWith { argsObject.optString(it) }
        return AgentDecision(safeAction, if (safeAction == AgentAction.CALL_TOOL) toolId else "", args, response.optString("reason").take(200))
    }

    suspend fun generalAnswer(workerUrl: String, authorization: String?, modelProvider: String, query: String): GroundedAnswer {
        val response = postJson(workerUrl.trimEnd('/') + "/v1/agent/general", authorization, JSONObject().put("modelProvider", modelProvider).put("query", query))
        return parseAnswer(response, emptySet(), false)
    }

    suspend fun finalAnswer(
        workerUrl: String,
        authorization: String?,
        modelProvider: String,
        query: String,
        observations: List<AgentObservation>,
    ): GroundedAnswer {
        val response = postJson(
            workerUrl.trimEnd('/') + "/v1/agent/final",
            authorization,
            JSONObject().put("modelProvider", modelProvider).put("query", query).put("observations", observationsJson(observations)),
        )
        val validIds = observations.flatMap(AgentObservation::evidence).mapTo(hashSetOf()) { "EVIDENCE:${it.ownerId}" }
        return parseAnswer(response, validIds, validIds.isNotEmpty())
    }

    private fun observationsJson(observations: List<AgentObservation>) = JSONArray(observations.take(3).map { observation ->
        JSONObject().put("toolId", observation.toolId).put("content", observation.content.take(5000))
            .put("evidence", JSONArray(observation.evidence.take(16).map { item ->
                JSONObject().put("evidenceId", "EVIDENCE:${item.ownerId}").put("bookTitle", item.bookTitle)
                    .put("bookId", item.bookId).put("chapterTitle", item.chapterTitle)
                    .put("position", listOf(item.bookTitle, item.chapterTitle).filter(String::isNotBlank).joinToString(" · "))
                    .put("scope", item.scope).put("content", item.content)
            }))
    })

    private fun parseAnswer(response: JSONObject, validIds: Set<String>, requireCitations: Boolean): GroundedAnswer {
        fun points(name: String): List<AnswerPoint> {
            val items = response.optJSONArray(name) ?: JSONArray()
            return (0 until items.length()).mapNotNull { index ->
                val item = items.optJSONObject(index) ?: return@mapNotNull null
                val statement = item.optString("statement").trim().takeIf(String::isNotBlank) ?: return@mapNotNull null
                val refs = item.optJSONArray("citations") ?: JSONArray()
                val citations = (0 until refs.length()).mapNotNull { refIndex ->
                    val ref = refs.optJSONObject(refIndex) ?: return@mapNotNull null
                    ref.optString("evidenceId").takeIf(validIds::contains)?.let { AnswerCitation(it, ref.optString("reason")) }
                }.distinctBy(AnswerCitation::citationId)
                AnswerPoint(statement, citations)
            }
        }
        return AnswerIntegrityValidator.validate(
            GroundedAnswer(response.optString("directAnswer"), points("keyPoints"), points("counterEvidence"), if (response.isNull("uncertainty")) "" else response.optString("uncertainty"), response.optString("responseMode", "DIRECT"), if (response.isNull("followUp")) null else response.optString("followUp").takeIf(String::isNotBlank)),
            validIds,
            requireCitations,
        )
    }

    /** 设置页"测试 AI 连接"用的最小直连探测：验证钥匙与网络，返回模型回复原文。 */
    suspend fun probeConnection(modelProvider: String): String {
        val payload = JSONObject()
            .put("modelProvider", modelProvider)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "连接测试。请只回复两个字：正常")))
        val response = postJson(AiGateway.DIRECT_BASE_URL + "/v1/ping", null, payload)
        return response.optString("content").trim()
    }

    private suspend fun postJson(url: String, authorization: String?, payload: JSONObject): JSONObject {
        val http = gateway.post(url, authorization, AiGateway.body(payload.toString()))
        val raw = (if (http.isSuccessful) http.body() else http.errorBody())?.string().orEmpty()
        val response = runCatching { JSONObject(raw) }.getOrElse { error("AI 服务返回了无法解析的响应（HTTP ${http.code()}）") }
        if (!http.isSuccessful) error(response.optJSONObject("error")?.optString("message").orEmpty().ifBlank { "AI 服务请求失败（HTTP ${http.code()}）" })
        response.optJSONObject("error")?.let { error(it.optString("message", "AI 服务处理失败")) }
        return response
    }
}
