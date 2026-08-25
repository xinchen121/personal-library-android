package com.xinchen.personallibrary.data

import com.xinchen.personallibrary.data.local.LibraryDao
import com.xinchen.personallibrary.data.local.TimelineEvidenceEntity
import com.xinchen.personallibrary.data.local.TimelineFindingEntity
import com.xinchen.personallibrary.data.local.TimelinePeriodEntity
import com.xinchen.personallibrary.data.remote.AiGateway
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import org.json.JSONArray
import org.json.JSONObject

data class TimelineEvidence(
    val id: Long,
    val content: String,
    val source: String,
    val date: String,
)

data class TimelineFinding(
    val id: String,
    val topic: String,
    val layer: String,
    val content: String,
    val status: String,
    val confidence: Float,
    val evidence: List<TimelineEvidence>,
)

data class TimelinePeriod(
    val id: String,
    val startDate: String,
    val endDate: String,
    val title: String,
    val dominantState: String,
    val summary: String,
    val confidence: Float,
    val topics: Set<String>,
    val findings: List<TimelineFinding>,
    val userNarrative: String = "",
    val changeFromPrevious: String = "",
)

class TimelineRepository(
    private val dao: LibraryDao,
    private val gateway: AiGateway,
    private val zoneId: ZoneId = ZoneId.systemDefault(),
) {
    companion object { private const val MAX_EVIDENCE = 72 }

    val periods: Flow<List<TimelinePeriod>> = combine(
        dao.observeTimelinePeriods(),
        dao.observeTimelineFindings(),
        dao.observeTimelineEvidence(),
    ) { periods, findings, evidence ->
        val evidenceByFinding = evidence.groupBy { it.findingId }
        val findingsByPeriod = findings.groupBy { it.periodId }
        periods.map { period ->
            TimelinePeriod(
                id = period.id,
                startDate = date(period.startAt, zoneId),
                endDate = date(period.endAt, zoneId),
                title = period.title,
                dominantState = period.dominantState,
                summary = period.summary,
                confidence = period.confidence,
                topics = period.topics.split('|').filter(String::isNotBlank).toSet(),
                findings = findingsByPeriod[period.id].orEmpty().map { finding ->
                    TimelineFinding(
                        finding.id, finding.topic, finding.layer, finding.content, finding.status, finding.confidence,
                        evidenceByFinding[finding.id].orEmpty().map { item ->
                            TimelineEvidence(item.evidenceChunkId, item.content, listOf(item.bookTitle, item.chapterTitle).filter(String::isNotBlank).joinToString(" · "), date(normalizeSeconds(item.createdAt), zoneId))
                        },
                    )
                },
                userNarrative = period.userNarrative,
                changeFromPrevious = period.changeFromPrevious,
            )
        }
    }

    suspend fun generate(workerUrl: String, authorization: String?, force: Boolean = false, modelProvider: String = AiModels.DEFAULT_ID): Int {
        if (workerUrl.isBlank() || (!force && dao.getTimelinePeriodCount() > 0)) return 0
        val selected = TimelineEvidencePolicy.select(dao.getAllEvidenceChunks(), MAX_EVIDENCE, zoneId)
        if (selected.isEmpty()) return 0
        val validEvidenceIds = selected.mapTo(hashSetOf()) { it.id }
        val payload = JSONObject()
            .put("modelProvider", modelProvider)
            .put("analysisMeta", JSONObject()
                .put("asOfDate", LocalDate.now(zoneId).toString())
                .put("timezone", zoneId.id)
                .put("promptVersion", "timeline-v1-grounded-2"))
            .put("evidence", JSONArray(selected.map { item ->
                val descriptor = TimelineEvidencePolicy.describe(item, zoneId)
                JSONObject()
                    .put("evidenceId", descriptor.evidenceId)
                    .put("date", descriptor.date)
                    .put("yearMonth", descriptor.yearMonth)
                    .put("sourceType", descriptor.sourceType)
                    .put("authorType", descriptor.authorType)
                    .put("semanticType", descriptor.semanticType)
                    .put("sourceId", descriptor.sourceId)
                    .put("bookId", descriptor.bookId)
                    .put("bookTitle", descriptor.bookTitle)
                    .put("chapterTitle", descriptor.chapterTitle)
                    .put("mood", descriptor.mood)
                    .put("content", descriptor.content)
            }))
            .put("profileClaims", JSONArray(dao.getActiveProfileClaims()
                .filter { it.layer != "NARRATIVE" && it.status == "CONFIRMED" }
                .take(80).map { item ->
                JSONObject().put("id", item.id).put("layer", item.layer).put("status", item.status).put("statement", item.statement).put("confidence", item.confidence)
            }))
            .put("recentMessages", JSONArray())
        val response = postJson(workerUrl.trimEnd('/') + "/v1/timeline/generate", authorization, payload)
        val periodItems = response.optJSONArray("periods") ?: JSONArray()
        val periods = mutableListOf<TimelinePeriodEntity>()
        val findings = mutableListOf<TimelineFindingEntity>()
        val links = mutableListOf<TimelineEvidenceEntity>()
        for (periodIndex in 0 until periodItems.length()) {
            val item = periodItems.optJSONObject(periodIndex) ?: continue
            val start = parseDate(item.optString("startDate")) ?: continue
            val end = parseDate(item.optString("endDate")) ?: start
            val title = item.optString("title").trim()
            val dominantState = item.optString("dominantState").trim()
            val summary = item.optString("summary").trim()
            if (title.isBlank() || dominantState.isBlank() || summary.isBlank()) continue
            val periodId = hash("$start|$end|$title")
            val topics = strings(item.optJSONArray("topics")).filter { it in allowedTopics }.joinToString("|")
            periods += TimelinePeriodEntity(
                id = periodId,
                startAt = start,
                endAt = end,
                title = title,
                dominantState = dominantState,
                summary = summary,
                confidence = item.optDouble("confidence", 0.5).coerceIn(0.0, 1.0).toFloat(),
                topics = topics,
                userNarrative = cleanNarrative(item.optString("userNarrative")).ifBlank { summary },
                changeFromPrevious = cleanNarrative(item.optString("changeFromPrevious")),
            )
            val findingItems = item.optJSONArray("findings") ?: JSONArray()
            for (findingIndex in 0 until findingItems.length()) {
                val finding = findingItems.optJSONObject(findingIndex) ?: continue
                val content = finding.optString("content").trim()
                val layer = finding.optString("layer").uppercase()
                if (content.isBlank() || layer !in setOf("FACT", "OPINION", "INFERENCE")) continue
                val findingId = hash("$periodId|$layer|$content")
                val evidenceIds = strings(finding.optJSONArray("evidenceIds"))
                    .mapNotNull(String::toLongOrNull)
                    .filter { it in validEvidenceIds }
                    .distinct()
                if (evidenceIds.isEmpty()) continue
                findings += TimelineFindingEntity(
                    findingId, periodId, finding.optString("topic", "其他"), layer, content,
                    if (layer == "INFERENCE") "PENDING" else "CONFIRMED",
                    finding.optDouble("confidence", 0.5).coerceIn(0.0, 1.0).toFloat(),
                )
                evidenceIds.forEach { links += TimelineEvidenceEntity(findingId, it) }
            }
        }
        val supportedPeriodIds = findings.mapTo(hashSetOf(), TimelineFindingEntity::periodId)
        val supportedPeriods = periods.filter { it.id in supportedPeriodIds }
        require(supportedPeriods.isNotEmpty()) { "AI 模型没有生成带有效证据的时间阶段" }
        dao.replaceTimeline(supportedPeriods, findings.filter { it.periodId in supportedPeriodIds }, links.distinct())
        return supportedPeriods.size
    }

    private suspend fun postJson(url: String, authorization: String?, payload: JSONObject): JSONObject {
        val http = gateway.post(url, authorization, AiGateway.body(payload.toString()))
        val raw = (if (http.isSuccessful) http.body() else http.errorBody())?.string().orEmpty()
        val response = runCatching { JSONObject(raw) }.getOrElse { error("AI Worker 返回了无法解析的时间轴响应（HTTP ${http.code()}）") }
        if (!http.isSuccessful) error(response.optJSONObject("error")?.optString("message").orEmpty().ifBlank { "时间轴请求失败（HTTP ${http.code()}）" })
        return response
    }

    private fun strings(items: JSONArray?): List<String> = if (items == null) emptyList() else (0 until items.length()).mapNotNull { items.optString(it).takeIf(String::isNotBlank) }
    private fun parseDate(value: String): Long? = runCatching { LocalDate.parse(value).atStartOfDay(zoneId).toEpochSecond() }.getOrNull()
    private fun hash(value: String): String = MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
    private fun cleanNarrative(value: String): String = value
        .replace(Regex("(?i)\\b(?:FACT|OPINION|INFERENCE|EVIDENCE)\\s*[:：]?"), "")
        .replace(Regex("(?:事实层|观点层|推理层|证据层)\\s*[:：]?"), "")
        .replace(Regex("\\s{2,}"), " ")
        .trim()
}

private val allowedTopics = setOf("自我成长", "情绪", "关系", "工作", "阅读", "价值观", "其他")
private fun normalizeSeconds(value: Long): Long = if (value > 10_000_000_000L) value / 1000 else value
private fun date(epochSeconds: Long, zoneId: ZoneId): String = Instant.ofEpochSecond(epochSeconds).atZone(zoneId).toLocalDate().toString()
