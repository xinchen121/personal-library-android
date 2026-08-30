package com.xinchen.personallibrary.data

import com.xinchen.personallibrary.infrastructure.local.LibraryDao
import com.xinchen.personallibrary.infrastructure.ai.AiGateway
import org.json.JSONArray
import org.json.JSONObject

internal object RecommendationExplanationText {
    fun normalize(value: String): String = value
        .replace(Regex("\\s*\\n+\\s*"), " ")
        .replace(Regex("\\b(?:FACT|OPINION|INFERENCE)\\b\\s*[:：]?", RegexOption.IGNORE_CASE), "")
        .replace(Regex("(?:事实层|观点层|推理层)\\s*[:：]?"), "")
        .replace(Regex("\\s{2,}"), " ")
        .trim()
        .take(800)

    fun fragment(value: String): String = normalize(value).trimEnd('。', '！', '!', '？', '?', '；', ';', '，', ',', ' ')
}

internal object RecommendationExplanationIntegrity {
    fun merge(original: RecommendationCard, paragraph: String, topics: List<String>, caveat: String): RecommendationCard = original.copy(
        reasonNow = paragraph,
        matchedTopics = topics.ifEmpty { original.matchedTopics },
        caveat = caveat.ifBlank { original.caveat },
    )
}

class RecommendationExplanationRepository(
    private val dao: LibraryDao,
    private val gateway: AiGateway,
) {
    suspend fun enrich(
        workerUrl: String,
        authorization: String?,
        modelProvider: String,
        cards: List<RecommendationCard>,
    ): List<RecommendationCard> {
        if (cards.isEmpty()) return emptyList()
        val timeline = dao.getRecentTimelinePeriods(1).firstOrNull() ?: return cards
        val narrative = dao.getProfileClaim(ProfileRepository.NARRATIVE_ID)?.statement.orEmpty()
        val candidates = dao.getRecommendationCandidates().associateBy { it.id }
        val fallbackCards = cards.map { card ->
            val candidate = candidates[card.book.id]
            val explanation = fallbackParagraph(card, narrative, timeline.summary, candidate?.intro.orEmpty(), candidate?.category.orEmpty())
            card.copy(reasonNow = explanation).also { updated -> update(updated) }
        }
        if (workerUrl.isBlank()) return fallbackCards

        val findings = dao.getTimelineFindings(timeline.id)
        val payload = JSONObject()
            .put("modelProvider", modelProvider)
            .put("profile", narrative.take(2_000))
            .put("context", "当前月度小传：${timeline.title}；核心主题：${timeline.coreTopic.ifBlank { timeline.dominantState }}；月度概括：${timeline.summary}；关注主题：${timeline.topics.replace('|', '、')}")
            .put("candidateBooks", JSONArray(fallbackCards.map { card ->
                val candidate = candidates[card.book.id]
                JSONObject()
                    .put("bookId", card.book.id)
                    .put("title", card.book.title)
                    .put("author", card.book.author)
                    .put("intro", card.book.intro.ifBlank { candidate?.intro.orEmpty() }.take(1_200))
                    .put("category", card.book.category.ifBlank { candidate?.category.orEmpty() })
                    .put("readingState", card.book.readingState)
                    .put("currentReason", card.reasonNow)
                    .put("discoveryReason", candidate?.discoveryReason.orEmpty())
            }))
            .put("evidence", JSONArray(findings.map { finding ->
                JSONObject()
                    .put("evidenceId", "finding:${finding.id}")
                    .put("topic", finding.topic)
                    .put("layer", finding.layer)
                    .put("content", finding.content)
                    .put("confidence", finding.confidence)
            }))
        val response = runCatching {
            postJson(workerUrl.trimEnd('/') + "/v1/recommendations/explain", authorization, payload)
        }.getOrElse {
            // 推荐解释是增强能力；网关暂时不可用时仍保留本地可解释推荐。
            return fallbackCards
        }
        val byBook = fallbackCards.associateBy { it.book.id }
        val explained = mutableMapOf<String, RecommendationCard>()
        val items = response.optJSONArray("recommendations") ?: JSONArray()
        for (index in 0 until items.length()) {
            val item = items.optJSONObject(index) ?: continue
            val original = byBook[item.optString("bookId")] ?: continue
            val paragraph = RecommendationExplanationText.normalize(item.optString("reasonNow"))
            if (paragraph.length < 40) continue
            val updated = RecommendationExplanationIntegrity.merge(
                original,
                paragraph,
                strings(item.optJSONArray("matchedTopics")),
                item.optString("caveat"),
            )
            update(updated)
            explained[updated.book.id] = updated
        }
        return fallbackCards.map { explained[it.book.id] ?: it }
    }

    private fun fallbackParagraph(card: RecommendationCard, profile: String, timeline: String, intro: String, category: String): String {
        val focus = card.matchedTopics.joinToString("、").ifBlank { "近期正在形成的关注" }
        val state = RecommendationExplanationText.fragment(timeline.take(90).ifBlank { profile.take(90) }.ifBlank { "你正在重新整理自己的阅读方向" })
        val bookValue = RecommendationExplanationText.fragment(intro.take(100).ifBlank {
            if (category.isNotBlank()) "它从“$category”这一方向提供新的材料" else "它可以提供一条尚未展开的阅读线索"
        })
        return RecommendationExplanationText.normalize(
            "你最近的月度小传呈现出这样的重点：$state。你尚未读过《${card.book.title}》，$bookValue，这与“$focus”形成了具体连接，但不会把书中的观点预先当成你的结论。可以先从目录中最贴近“${card.matchedTopics.firstOrNull() ?: "当前问题"}”的章节开始，再判断它是否真的适合你。",
        )
    }

    private suspend fun update(card: RecommendationCard) {
        dao.updateRecommendationExplanation(card.id, card.book.id, card.reasonNow, card.caveat, card.matchedTopics.joinToString("|"), card.fitType, card.score)
    }

    private suspend fun postJson(url: String, authorization: String?, payload: JSONObject): JSONObject {
        val http = gateway.post(url, authorization, AiGateway.body(payload.toString()))
        val raw = (if (http.isSuccessful) http.body() else http.errorBody())?.string().orEmpty()
        val response = runCatching { JSONObject(raw) }.getOrElse { error("AI 服务返回了无法解析的推荐说明（HTTP ${http.code()}）") }
        if (!http.isSuccessful) error(response.optJSONObject("error")?.optString("message").orEmpty().ifBlank { "推荐说明请求失败（HTTP ${http.code()}）" })
        return response
    }

    private fun strings(items: JSONArray?): List<String> = if (items == null) emptyList() else (0 until items.length()).mapNotNull { items.optString(it).trim().takeIf(String::isNotBlank) }.take(6)
}
