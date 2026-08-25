package com.xinchen.personallibrary.data

import com.xinchen.personallibrary.data.local.LibraryDao
import com.xinchen.personallibrary.data.local.TimelineEvidenceEntity
import com.xinchen.personallibrary.data.local.TimelineFindingEntity
import com.xinchen.personallibrary.data.local.TimelinePeriodEntity
import com.xinchen.personallibrary.data.remote.AiGateway
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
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
    val yearMonth: String = "",
    val coreTopic: String = "",
    val secondaryTopics: Set<String> = emptySet(),
    val evidenceQuality: String = "LEGACY",
    val evidenceCount: Int = 0,
)

class TimelineRepository(
    private val dao: LibraryDao,
    private val gateway: AiGateway,
    private val zoneId: ZoneId = ZoneId.systemDefault(),
) {
    companion object {
        private const val MAX_EVIDENCE = 72
        private const val MAX_MONTHS_PER_REQUEST = 6
    }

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
                yearMonth = period.yearMonth.ifBlank { date(period.startAt, zoneId).take(7) },
                coreTopic = period.coreTopic.ifBlank { period.topics.split('|').firstOrNull(String::isNotBlank).orEmpty() },
                secondaryTopics = period.secondaryTopics.split('|').filter(String::isNotBlank).toSet(),
                evidenceQuality = period.evidenceQuality,
                evidenceCount = period.evidenceCount,
            )
        }
    }

    suspend fun generate(workerUrl: String, authorization: String?, force: Boolean = false, modelProvider: String = AiModels.DEFAULT_ID): Int {
        if (workerUrl.isBlank() || (!force && dao.getTimelinePeriodCount() > 0)) return 0
        val selected = TimelineEvidencePolicy.select(dao.getAllEvidenceChunks(), MAX_EVIDENCE, zoneId)
        if (selected.isEmpty()) return 0
        val descriptors = selected.map { TimelineEvidencePolicy.describe(it, zoneId) }
        val evidenceMonthById = descriptors.associate { it.evidenceId.toLong() to it.yearMonth }
        val evidenceByMonth = descriptors.groupBy(TimelineEvidenceDescriptor::yearMonth).toSortedMap()
        val profileClaims = JSONArray(dao.getActiveProfileClaims()
            .filter { it.layer != "NARRATIVE" && it.status == "CONFIRMED" }
            .take(80).map { item ->
                JSONObject().put("id", item.id).put("layer", item.layer).put("status", item.status).put("statement", item.statement).put("confidence", item.confidence)
            })
        val responseItems = mutableListOf<JSONObject>()
        var previousMonth: JSONObject? = null
        var usesMonthlyContract = false
        evidenceByMonth.entries.chunked(MAX_MONTHS_PER_REQUEST).forEach { batch ->
            val requestedMonths = batch.map { it.key }
            val meta = JSONObject()
                .put("asOfDate", LocalDate.now(zoneId).toString())
                .put("timezone", zoneId.id)
                .put("promptVersion", "timeline-v2-monthly-1")
                .put("requestedMonths", JSONArray(requestedMonths))
            previousMonth?.let { meta.put("previousMonth", it) }
            val payload = JSONObject()
                .put("modelProvider", modelProvider)
                .put("analysisMeta", meta)
                .put("evidence", JSONArray(batch.flatMap { it.value }.map(::descriptorJson)))
                .put("profileClaims", profileClaims)
                .put("recentMessages", JSONArray())
            val response = postJson(workerUrl.trimEnd('/') + "/v1/timeline/generate", authorization, payload)
            val monthlyItems = response.optJSONArray("months")
            val items = monthlyItems ?: response.optJSONArray("periods") ?: JSONArray()
            if (monthlyItems != null) {
                usesMonthlyContract = true
                val returnedMonths = (0 until items.length()).mapNotNull { items.optJSONObject(it)?.optString("yearMonth") }.toSet()
                require(returnedMonths == requestedMonths.toSet()) { "AI 模型没有覆盖全部请求月份" }
            }
            for (index in 0 until items.length()) items.optJSONObject(index)?.let(responseItems::add)
            items.optJSONObject(items.length() - 1)?.let { last ->
                previousMonth = JSONObject()
                    .put("yearMonth", last.optString("yearMonth").ifBlank { last.optString("startDate").take(7) })
                    .put("title", last.optString("title"))
                    .put("coreTopic", last.optString("coreTopic").ifBlank { strings(last.optJSONArray("topics")).firstOrNull().orEmpty() })
                    .put("summary", last.optString("summary"))
            }
        }
        val periods = mutableListOf<TimelinePeriodEntity>()
        val findings = mutableListOf<TimelineFindingEntity>()
        val links = mutableListOf<TimelineEvidenceEntity>()
        val asOfDate = LocalDate.now(zoneId)
        responseItems.forEach { item ->
            val yearMonthText = item.optString("yearMonth").ifBlank { item.optString("startDate").take(7) }
            val yearMonth = runCatching { YearMonth.parse(yearMonthText) }.getOrNull() ?: return@forEach
            if (yearMonthText !in evidenceByMonth) return@forEach
            val start = yearMonth.atDay(1).atStartOfDay(zoneId).toEpochSecond()
            val monthEnd = yearMonth.atEndOfMonth()
            val endDate = if (YearMonth.from(asOfDate) == yearMonth && asOfDate < monthEnd) asOfDate else monthEnd
            val end = endDate.atStartOfDay(zoneId).toEpochSecond()
            val title = item.optString("title").trim()
            val legacyTopics = strings(item.optJSONArray("topics")).filter { it in monthlyTopics }
            val coreTopic = item.optString("coreTopic").takeIf { it in monthlyTopics }
                ?: legacyTopics.firstOrNull()
                ?: "自我成长"
            val secondaryTopics = (strings(item.optJSONArray("secondaryTopics")) + legacyTopics)
                .filter { it in monthlyTopics && it != coreTopic }
                .distinct()
                .take(2)
            val narrative = cleanNarrative(item.optString("userNarrative"))
            val summary = cleanNarrative(item.optString("summary")).ifBlank { narrative.take(120) }
            val dominantState = cleanNarrative(item.optString("dominantState")).ifBlank { coreTopic }
            if (title.isBlank() || summary.isBlank() || narrative.isBlank()) return@forEach
            val periodId = hash("month:$yearMonthText")
            val monthEvidence = evidenceByMonth.getValue(yearMonthText)
            val evidenceQuality = item.optString("evidenceQuality").takeIf { it in setOf("LOW", "MEDIUM", "HIGH") }
                ?: evidenceQuality(monthEvidence)
            periods += TimelinePeriodEntity(
                id = periodId,
                startAt = start,
                endAt = end,
                title = title,
                dominantState = dominantState,
                summary = summary,
                confidence = item.optDouble("confidence", 0.5).coerceIn(0.0, 1.0).toFloat(),
                topics = (listOf(coreTopic) + secondaryTopics).joinToString("|"),
                userNarrative = narrative,
                changeFromPrevious = cleanNarrative(item.optString("changeFromPrevious")),
                yearMonth = yearMonthText,
                coreTopic = coreTopic,
                secondaryTopics = secondaryTopics.joinToString("|"),
                evidenceQuality = evidenceQuality,
                evidenceCount = monthEvidence.size,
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
                    .filter { evidenceMonthById[it] == yearMonthText }
                    .distinct()
                if (evidenceIds.isEmpty()) continue
                findings += TimelineFindingEntity(
                    findingId, periodId, finding.optString("topic").takeIf { it in allowedFindingTopics } ?: coreTopic, layer, content,
                    if (layer == "INFERENCE") "PENDING" else "CONFIRMED",
                    finding.optDouble("confidence", 0.5).coerceIn(0.0, 1.0).toFloat(),
                )
                evidenceIds.forEach { links += TimelineEvidenceEntity(findingId, it) }
            }
        }
        val supportedPeriodIds = findings.mapTo(hashSetOf(), TimelineFindingEntity::periodId)
        val supportedPeriods = periods.filter { it.id in supportedPeriodIds }
        if (usesMonthlyContract) require(supportedPeriods.map(TimelinePeriodEntity::yearMonth).toSet() == evidenceByMonth.keys) { "AI 模型生成的月度小传缺少有效证据" }
        require(supportedPeriods.isNotEmpty()) { "AI 模型没有生成带有效证据的月度小传" }
        dao.replaceTimeline(supportedPeriods, findings.filter { it.periodId in supportedPeriodIds }, links.distinct())
        return supportedPeriods.size
    }

    private fun descriptorJson(item: TimelineEvidenceDescriptor): JSONObject = JSONObject()
        .put("evidenceId", item.evidenceId)
        .put("date", item.date)
        .put("yearMonth", item.yearMonth)
        .put("sourceType", item.sourceType)
        .put("authorType", item.authorType)
        .put("semanticType", item.semanticType)
        .put("sourceId", item.sourceId)
        .put("bookId", item.bookId)
        .put("bookTitle", item.bookTitle)
        .put("chapterTitle", item.chapterTitle)
        .put("mood", item.mood)
        .put("content", item.content)

    private fun evidenceQuality(items: List<TimelineEvidenceDescriptor>): String {
        val userExpressions = items.count { it.authorType == "USER" && it.semanticType == "USER_EXPRESSION" }
        val sourceTypes = items.map(TimelineEvidenceDescriptor::sourceType).toSet().size
        return if (userExpressions >= 4 && sourceTypes >= 2) "HIGH" else if (userExpressions >= 2 || items.size >= 4) "MEDIUM" else "LOW"
    }

    private suspend fun postJson(url: String, authorization: String?, payload: JSONObject): JSONObject {
        val http = gateway.post(url, authorization, AiGateway.body(payload.toString()))
        val raw = (if (http.isSuccessful) http.body() else http.errorBody())?.string().orEmpty()
        val response = runCatching { JSONObject(raw) }.getOrElse { error("AI Worker 返回了无法解析的时间轴响应（HTTP ${http.code()}）") }
        if (!http.isSuccessful) error(response.optJSONObject("error")?.optString("message").orEmpty().ifBlank { "时间轴请求失败（HTTP ${http.code()}）" })
        return response
    }

    private fun strings(items: JSONArray?): List<String> = if (items == null) emptyList() else (0 until items.length()).mapNotNull { items.optString(it).takeIf(String::isNotBlank) }
    private fun hash(value: String): String = MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
    private fun cleanNarrative(value: String): String = value
        .replace(Regex("(?i)\\b(?:FACT|OPINION|INFERENCE|EVIDENCE)\\s*[:：]?"), "")
        .replace(Regex("(?:事实层|观点层|推理层|证据层)\\s*[:：]?"), "")
        .replace(Regex("\\s{2,}"), " ")
        .trim()
}

private val monthlyTopics = setOf("自我成长", "情绪", "价值观", "关系", "工作", "阅读")
private val allowedFindingTopics = monthlyTopics + "其他"
private fun normalizeSeconds(value: Long): Long = if (value > 10_000_000_000L) value / 1000 else value
private fun date(epochSeconds: Long, zoneId: ZoneId): String = Instant.ofEpochSecond(epochSeconds).atZone(zoneId).toLocalDate().toString()
