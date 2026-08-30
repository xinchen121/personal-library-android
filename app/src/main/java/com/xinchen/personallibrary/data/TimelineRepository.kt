package com.xinchen.personallibrary.data

import com.xinchen.personallibrary.infrastructure.local.LibraryDao
import com.xinchen.personallibrary.infrastructure.local.EvidenceChunkEntity
import com.xinchen.personallibrary.infrastructure.local.TimelineDarkLineEntryEntity
import com.xinchen.personallibrary.infrastructure.local.TimelineDarkLineEvidenceEntity
import com.xinchen.personallibrary.infrastructure.local.TimelineDarkLineFindingEntity
import com.xinchen.personallibrary.infrastructure.local.TimelineEvidenceEntity
import com.xinchen.personallibrary.infrastructure.local.TimelineFindingEntity
import com.xinchen.personallibrary.infrastructure.local.TimelinePeriodEntity
import com.xinchen.personallibrary.infrastructure.ai.AiGateway
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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

data class TimelineDarkLineFinding(
    val id: String,
    val layer: String,
    val content: String,
    val status: String,
    val confidence: Float,
    val evidence: List<TimelineEvidence>,
)

data class TimelineDarkLineEntry(
    val id: String,
    val lineId: String,
    val yearMonth: String,
    val title: String,
    val narrative: String,
    val changeFromPrevious: String,
    val confidence: Float,
    val evidenceQuality: String,
    val evidenceCount: Int,
    val findings: List<TimelineDarkLineFinding>,
)

data class TimelineDarkLine(
    val id: String,
    val title: String,
    val path: String,
    val description: String,
    val entries: List<TimelineDarkLineEntry>,
)

object TimelineDarkLineCatalog {
    val all = listOf(
        TimelineDarkLine("SELF_DIRECTION", "自我主导", "从外部推动到主动选择", "看见你如何把注意力和决定权逐渐收回自己手中。", emptyList()),
        TimelineDarkLine("EMOTION_REGULATION", "情绪调节", "从被牵引到识别与涵容", "看见你如何识别情绪、容纳波动，并形成自己的调节方式。", emptyList()),
        TimelineDarkLine("VALUE_ORDER", "价值秩序", "从外部标准到内在排序", "看见你如何形成自己的取舍顺序，并让价值进入真实选择。", emptyList()),
        TimelineDarkLine("RELATION_BOUNDARY", "关系边界", "从迎合或回避到清楚表达", "看见你如何区分责任、需要与边界，在关系中保留自己。", emptyList()),
        TimelineDarkLine("ACTION_CREATION", "行动与创造", "从吸收到实际尝试", "看见想法、工作和阅读如何逐渐落到行动与持续创造。", emptyList()),
    )
    val ids = all.mapTo(linkedSetOf(), TimelineDarkLine::id)
}

enum class DarkLineGenerationStatus {
    AVAILABLE, AVAILABLE_WITH_REJECTIONS, REJECTED_UNSAFE_OUTPUT,
    INSUFFICIENT_EVIDENCE, UNSUPPORTED, NO_EVIDENCE, ALREADY_CURRENT,
}

data class TimelineGenerationResult(
    val monthlyPeriodsGenerated: Int,
    val darkLineEntries: Int,
    val darkLineStatus: DarkLineGenerationStatus,
    val darkLineEntriesRejected: Int = 0,
)

private data class DarkLineGenerationResult(val entryCount: Int, val supported: Boolean, val rejectedEntryCount: Int = 0)

private data class TimelineGenerationContext(
    val evidenceMonthById: Map<Long, String>,
    val evidenceDescriptorById: Map<Long, TimelineEvidenceDescriptor>,
    val evidenceByMonth: Map<String, List<TimelineEvidenceDescriptor>>,
    val profileClaims: JSONArray,
)

private data class MonthlyResponseItems(val items: List<JSONObject>, val usesMonthlyContract: Boolean)

private data class GeneratedMonthlyTimeline(
    val periods: List<TimelinePeriodEntity>,
    val findings: List<TimelineFindingEntity>,
    val links: List<TimelineEvidenceEntity>,
)

private data class ParsedMonthlyPeriod(
    val period: TimelinePeriodEntity,
    val findings: List<TimelineFindingEntity>,
    val links: List<TimelineEvidenceEntity>,
)

private data class MonthlyPeriodHeader(
    val yearMonth: YearMonth,
    val yearMonthText: String,
    val evidence: List<TimelineEvidenceDescriptor>,
    val title: String,
    val narrative: String,
    val summary: String,
    val coreTopic: String,
    val secondaryTopics: List<String>,
)

private data class ParsedDarkLineFinding(
    val finding: TimelineDarkLineFindingEntity,
    val links: List<TimelineDarkLineEvidenceEntity>,
    val evidenceIds: List<Long>,
)

private data class ParsedDarkLineEntry(
    val entry: TimelineDarkLineEntryEntity,
    val findings: List<TimelineDarkLineFindingEntity>,
    val links: List<TimelineDarkLineEvidenceEntity>,
)

class TimelineRepository(
    private val dao: LibraryDao,
    private val gateway: AiGateway,
    private val zoneId: ZoneId = ZoneId.systemDefault(),
) {
    companion object {
        private const val MAX_EVIDENCE = 72
        // 每批越少，单请求越短，越不容易在手机上被网络切换/省电中断（Software caused connection abort）
        private const val MAX_MONTHS_PER_REQUEST = 3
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

    val darkLines: Flow<List<TimelineDarkLine>> = combine(
        dao.observeTimelineDarkLineEntries(),
        dao.observeTimelineDarkLineFindings(),
        dao.observeTimelineDarkLineEvidence(),
    ) { entries, findings, evidence ->
        val evidenceByFinding = evidence.groupBy { it.findingId }
        val findingsByEntry = findings.groupBy { it.entryId }
        val entriesByLine = entries.groupBy { it.lineId }
        TimelineDarkLineCatalog.all.map { line ->
            line.copy(entries = entriesByLine[line.id].orEmpty().map { entry ->
                TimelineDarkLineEntry(
                    id = entry.id,
                    lineId = entry.lineId,
                    yearMonth = entry.yearMonth,
                    title = entry.title,
                    narrative = entry.narrative,
                    changeFromPrevious = entry.changeFromPrevious,
                    confidence = entry.confidence,
                    evidenceQuality = entry.evidenceQuality,
                    evidenceCount = entry.evidenceCount,
                    findings = findingsByEntry[entry.id].orEmpty().map { finding ->
                        TimelineDarkLineFinding(
                            id = finding.id,
                            layer = finding.layer,
                            content = finding.content,
                            status = finding.status,
                            confidence = finding.confidence,
                            evidence = evidenceByFinding[finding.id].orEmpty().map { item ->
                                TimelineEvidence(item.evidenceChunkId, item.content, listOf(item.bookTitle, item.chapterTitle).filter(String::isNotBlank).joinToString(" · "), date(normalizeSeconds(item.createdAt), zoneId))
                            },
                        )
                    },
                )
            }.sortedBy(TimelineDarkLineEntry::yearMonth))
        }
    }

    suspend fun generate(
        workerUrl: String,
        authorization: String?,
        force: Boolean = false,
        modelProvider: String = AiModels.DEFAULT_ID,
        onProgress: (String) -> Unit = {},
    ): TimelineGenerationResult {
        val existingPeriods = dao.getTimelinePeriodCount()
        val existingDarkLines = dao.getTimelineDarkLineEntryCount()
        generationShortcut(workerUrl, force, existingPeriods, existingDarkLines)?.let { return it }
        val selected = TimelineEvidencePolicy.select(dao.getAllEvidenceChunks(), MAX_EVIDENCE, zoneId)
        if (selected.isEmpty()) return TimelineGenerationResult(0, existingDarkLines, DarkLineGenerationStatus.NO_EVIDENCE)
        val context = buildGenerationContext(selected)
        // 月度小传与暗线都只从本地证据生成，互不依赖，并行请求把总时长砍半
        return coroutineScope {
            val monthly = async {
                if (force || existingPeriods == 0) {
                    generateMonthlyTimeline(workerUrl, authorization, modelProvider, context, onProgress)
                } else 0
            }
            val darkLines = async { generateDarkLines(workerUrl, authorization, modelProvider, context, onProgress) }
            val darkResult = darkLines.await()
            TimelineGenerationResult(monthly.await(), darkResult.entryCount, darkLineStatus(darkResult), darkResult.rejectedEntryCount)
        }
    }

    private fun generationShortcut(
        workerUrl: String,
        force: Boolean,
        existingPeriods: Int,
        existingDarkLines: Int,
    ): TimelineGenerationResult? = when {
        workerUrl.isBlank() -> TimelineGenerationResult(0, existingDarkLines, DarkLineGenerationStatus.UNSUPPORTED)
        !force && existingPeriods > 0 && existingDarkLines > 0 -> TimelineGenerationResult(0, existingDarkLines, DarkLineGenerationStatus.ALREADY_CURRENT)
        else -> null
    }

    private fun darkLineStatus(result: DarkLineGenerationResult): DarkLineGenerationStatus = when {
        !result.supported -> DarkLineGenerationStatus.UNSUPPORTED
        result.entryCount > 0 && result.rejectedEntryCount > 0 -> DarkLineGenerationStatus.AVAILABLE_WITH_REJECTIONS
        result.rejectedEntryCount > 0 -> DarkLineGenerationStatus.REJECTED_UNSAFE_OUTPUT
        result.entryCount == 0 -> DarkLineGenerationStatus.INSUFFICIENT_EVIDENCE
        else -> DarkLineGenerationStatus.AVAILABLE
    }

    private suspend fun generateMonthlyTimeline(
        workerUrl: String,
        authorization: String?,
        modelProvider: String,
        context: TimelineGenerationContext,
        onProgress: (String) -> Unit = {},
    ): Int {
        val response = requestMonthlyItems(workerUrl, authorization, modelProvider, context, onProgress)
        val generated = parseMonthlyTimeline(response.items, context)
        if (response.usesMonthlyContract) {
            require(generated.periods.map(TimelinePeriodEntity::yearMonth).toSet() == context.evidenceByMonth.keys) { "AI 模型生成的月度小传缺少有效证据" }
        }
        require(generated.periods.isNotEmpty()) { "AI 模型没有生成带有效证据的月度小传" }
        dao.replaceTimeline(generated.periods, generated.findings, generated.links)
        return generated.periods.size
    }

    private suspend fun buildGenerationContext(selected: List<EvidenceChunkEntity>): TimelineGenerationContext {
        val descriptors = selected.map { TimelineEvidencePolicy.describe(it, zoneId) }
        val profileClaims = JSONArray(dao.getActiveProfileClaims()
            .filter { it.layer != "NARRATIVE" && it.status == "CONFIRMED" }
            .take(80).map { item ->
                JSONObject().put("id", item.id).put("layer", item.layer).put("status", item.status).put("statement", item.statement).put("confidence", item.confidence)
            })
        return TimelineGenerationContext(
            evidenceMonthById = descriptors.associate { it.evidenceId.toLong() to it.yearMonth },
            evidenceDescriptorById = descriptors.associateBy { it.evidenceId.toLong() },
            evidenceByMonth = descriptors.groupBy(TimelineEvidenceDescriptor::yearMonth).toSortedMap(),
            profileClaims = profileClaims,
        )
    }

    private suspend fun requestMonthlyItems(
        workerUrl: String,
        authorization: String?,
        modelProvider: String,
        context: TimelineGenerationContext,
        onProgress: (String) -> Unit = {},
    ): MonthlyResponseItems {
        val responseItems = mutableListOf<JSONObject>()
        var previousMonth: JSONObject? = null
        var usesMonthlyContract = false
        val batches = context.evidenceByMonth.entries.chunked(MAX_MONTHS_PER_REQUEST)
        batches.forEachIndexed { batchIndex, batch ->
            onProgress("正在生成月度小传 第${batchIndex + 1}/${batches.size}批…")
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
                .put("profileClaims", context.profileClaims)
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
        return MonthlyResponseItems(responseItems, usesMonthlyContract)
    }

    private fun parseMonthlyTimeline(items: List<JSONObject>, context: TimelineGenerationContext): GeneratedMonthlyTimeline {
        val asOfDate = LocalDate.now(zoneId)
        val parsed = items.mapNotNull { parseMonthlyPeriod(it, context, asOfDate) }
        val supported = parsed.filter { it.findings.isNotEmpty() }
        return GeneratedMonthlyTimeline(
            periods = supported.map(ParsedMonthlyPeriod::period),
            findings = supported.flatMap(ParsedMonthlyPeriod::findings),
            links = supported.flatMap(ParsedMonthlyPeriod::links).distinct(),
        )
    }

    private fun parseMonthlyPeriod(item: JSONObject, context: TimelineGenerationContext, asOfDate: LocalDate): ParsedMonthlyPeriod? {
        val header = parseMonthlyPeriodHeader(item, context) ?: return null
        val periodId = hash("month:${header.yearMonthText}")
        val parsedFindings = jsonObjects(item.optJSONArray("findings"))
            .mapNotNull { parseMonthlyFinding(it, periodId, header.yearMonthText, header.coreTopic, context) }
        val period = buildMonthlyPeriod(item, header, periodId, asOfDate)
        return ParsedMonthlyPeriod(period, parsedFindings.map { it.first }, parsedFindings.flatMap { it.second })
    }

    private fun parseMonthlyPeriodHeader(item: JSONObject, context: TimelineGenerationContext): MonthlyPeriodHeader? {
        val yearMonthText = item.optString("yearMonth").ifBlank { item.optString("startDate").take(7) }
        val yearMonth = runCatching { YearMonth.parse(yearMonthText) }.getOrNull() ?: return null
        val monthEvidence = context.evidenceByMonth[yearMonthText] ?: return null
        val title = cleanNarrative(item.optString("title"))
        val narrative = cleanNarrative(item.optString("userNarrative"))
        val summary = cleanNarrative(item.optString("summary")).ifBlank { narrative.take(120) }
        if (title.isBlank() || summary.isBlank() || narrative.isBlank()) return null
        val legacyTopics = strings(item.optJSONArray("topics")).filter { it in monthlyTopics }
        val coreTopic = item.optString("coreTopic").takeIf { it in monthlyTopics } ?: legacyTopics.firstOrNull() ?: "自我成长"
        val secondaryTopics = (strings(item.optJSONArray("secondaryTopics")) + legacyTopics)
            .filter { it in monthlyTopics && it != coreTopic }.distinct().take(2)
        return MonthlyPeriodHeader(yearMonth, yearMonthText, monthEvidence, title, narrative, summary, coreTopic, secondaryTopics)
    }

    private fun buildMonthlyPeriod(
        item: JSONObject,
        header: MonthlyPeriodHeader,
        periodId: String,
        asOfDate: LocalDate,
    ): TimelinePeriodEntity {
        val monthEnd = header.yearMonth.atEndOfMonth()
        val endDate = if (YearMonth.from(asOfDate) == header.yearMonth && asOfDate < monthEnd) asOfDate else monthEnd
        return TimelinePeriodEntity(
            id = periodId,
            startAt = header.yearMonth.atDay(1).atStartOfDay(zoneId).toEpochSecond(),
            endAt = endDate.atStartOfDay(zoneId).toEpochSecond(),
            title = header.title,
            dominantState = cleanNarrative(item.optString("dominantState")).ifBlank { header.coreTopic },
            summary = header.summary,
            confidence = item.optDouble("confidence", 0.5).coerceIn(0.0, 1.0).toFloat(),
            topics = (listOf(header.coreTopic) + header.secondaryTopics).joinToString("|"),
            userNarrative = header.narrative,
            changeFromPrevious = cleanNarrative(item.optString("changeFromPrevious")),
            yearMonth = header.yearMonthText,
            coreTopic = header.coreTopic,
            secondaryTopics = header.secondaryTopics.joinToString("|"),
            evidenceQuality = item.optString("evidenceQuality").takeIf { it in evidenceQualityLevels } ?: evidenceQuality(header.evidence),
            evidenceCount = header.evidence.size,
        )
    }

    private fun parseMonthlyFinding(
        finding: JSONObject,
        periodId: String,
        yearMonth: String,
        coreTopic: String,
        context: TimelineGenerationContext,
    ): Pair<TimelineFindingEntity, List<TimelineEvidenceEntity>>? {
        val content = cleanNarrative(finding.optString("content"))
        val layer = finding.optString("layer").uppercase()
        if (content.isBlank() || layer !in findingLayers) return null
        val evidenceIds = validEvidenceIds(finding, yearMonth, layer, context)
        if (evidenceIds.isEmpty()) return null
        val findingId = hash("$periodId|$layer|$content")
        val entity = TimelineFindingEntity(
            findingId, periodId, finding.optString("topic").takeIf { it in allowedFindingTopics } ?: coreTopic, layer, content,
            if (layer == "INFERENCE") "PENDING" else "CONFIRMED",
            finding.optDouble("confidence", 0.5).coerceIn(0.0, 1.0).toFloat(),
        )
        return entity to evidenceIds.map { TimelineEvidenceEntity(findingId, it) }
    }

    private fun validEvidenceIds(finding: JSONObject, yearMonth: String, layer: String, context: TimelineGenerationContext): List<Long> {
        val ids = strings(finding.optJSONArray("evidenceIds")).mapNotNull(String::toLongOrNull)
            .filter { context.evidenceMonthById[it] == yearMonth }.distinct()
        if (layer == "OPINION" && ids.none { context.evidenceDescriptorById[it]?.isUserExpression() == true }) return emptyList()
        return ids
    }

    private suspend fun generateDarkLines(
        workerUrl: String,
        authorization: String?,
        modelProvider: String,
        context: TimelineGenerationContext,
        onProgress: (String) -> Unit = {},
    ): DarkLineGenerationResult {
        val entries = mutableListOf<TimelineDarkLineEntryEntity>()
        val findings = mutableListOf<TimelineDarkLineFindingEntity>()
        val links = mutableListOf<TimelineDarkLineEvidenceEntity>()
        val previousEntries = linkedMapOf<String, JSONObject>()
        var rejectedEntryCount = 0
        val batches = context.evidenceByMonth.entries.chunked(MAX_MONTHS_PER_REQUEST)
        batches.forEachIndexed { batchIndex, batch ->
            onProgress("正在整理五条暗线 第${batchIndex + 1}/${batches.size}批…")
            val requestedMonths = batch.map { it.key }
            val meta = JSONObject()
                .put("asOfDate", LocalDate.now(zoneId).toString())
                .put("timezone", zoneId.id)
                .put("promptVersion", "timeline-v3-dark-lines-1")
                .put("requestedMonths", JSONArray(requestedMonths))
                .put("previousEntries", JSONArray(previousEntries.values.toList()))
            val payload = JSONObject()
                .put("modelProvider", modelProvider)
                .put("analysisMeta", meta)
                .put("evidence", JSONArray(batch.flatMap { it.value }.map(::descriptorJson)))
                .put("profileClaims", context.profileClaims)
                .put("recentMessages", JSONArray())
            val response = postJsonOrNullOnNotFound(workerUrl.trimEnd('/') + "/v1/timeline/dark-lines/generate", authorization, payload)
                ?: return DarkLineGenerationResult(dao.getTimelineDarkLineEntryCount(), supported = false)
            rejectedEntryCount += response.optJSONObject("analysisMeta")?.optInt("rejectedEntryCount", 0) ?: 0
            val items = response.optJSONArray("entries") ?: JSONArray()
            parseDarkLineItems(items, requestedMonths.toSet(), context, entries, findings, links)
            for (index in 0 until items.length()) {
                val item = items.optJSONObject(index) ?: continue
                val lineId = item.optString("lineId")
                val yearMonth = item.optString("yearMonth")
                if (lineId in TimelineDarkLineCatalog.ids && yearMonth in requestedMonths) {
                    previousEntries[lineId] = JSONObject()
                        .put("lineId", lineId)
                        .put("yearMonth", yearMonth)
                        .put("title", item.optString("title"))
                        .put("narrative", item.optString("narrative"))
                }
            }
        }
        val supportedEntryIds = findings.mapTo(hashSetOf(), TimelineDarkLineFindingEntity::entryId)
        val supportedEntries = entries.filter { it.id in supportedEntryIds }
        dao.replaceTimelineDarkLines(
            supportedEntries,
            findings.filter { it.entryId in supportedEntryIds },
            links.distinct(),
        )
        return DarkLineGenerationResult(supportedEntries.size, supported = true, rejectedEntryCount)
    }

    private fun parseDarkLineItems(
        items: JSONArray,
        requestedMonths: Set<String>,
        context: TimelineGenerationContext,
        entries: MutableList<TimelineDarkLineEntryEntity>,
        findings: MutableList<TimelineDarkLineFindingEntity>,
        links: MutableList<TimelineDarkLineEvidenceEntity>,
    ) {
        jsonObjects(items).mapNotNull { parseDarkLineEntry(it, requestedMonths, context) }.forEach { parsed ->
            entries += parsed.entry
            findings += parsed.findings
            links += parsed.links
        }
    }

    private fun parseDarkLineEntry(item: JSONObject, requestedMonths: Set<String>, context: TimelineGenerationContext): ParsedDarkLineEntry? {
        val lineId = item.optString("lineId").takeIf { it in TimelineDarkLineCatalog.ids } ?: return null
        val yearMonth = item.optString("yearMonth").takeIf { it in requestedMonths && it in context.evidenceByMonth } ?: return null
        val title = cleanNarrative(item.optString("title"))
        val narrative = cleanNarrative(item.optString("narrative"))
        val change = cleanNarrative(item.optString("changeFromPrevious"))
        if (title.isBlank() || narrative.isBlank() || change.isBlank()) return null
        val entryId = hash("dark-line:$lineId:$yearMonth")
        val parsedFindings = jsonObjects(item.optJSONArray("findings"))
            .mapNotNull { parseDarkLineFinding(it, entryId, yearMonth, context) }
        if (parsedFindings.isEmpty()) return null
        val referencedIds = parsedFindings.flatMap(ParsedDarkLineFinding::evidenceIds).distinct()
        val referencedEvidence = context.evidenceByMonth.getValue(yearMonth)
            .filter { it.evidenceId.toLongOrNull() in referencedIds }
        val entry = TimelineDarkLineEntryEntity(
            id = entryId,
            lineId = lineId,
            yearMonth = yearMonth,
            title = title,
            narrative = narrative,
            changeFromPrevious = change,
            confidence = item.optDouble("confidence", 0.5).coerceIn(0.0, 1.0).toFloat(),
            evidenceQuality = evidenceQuality(referencedEvidence),
            evidenceCount = referencedIds.size,
        )
        return ParsedDarkLineEntry(entry, parsedFindings.map(ParsedDarkLineFinding::finding), parsedFindings.flatMap(ParsedDarkLineFinding::links))
    }

    private fun parseDarkLineFinding(
        finding: JSONObject,
        entryId: String,
        yearMonth: String,
        context: TimelineGenerationContext,
    ): ParsedDarkLineFinding? {
        val content = cleanNarrative(finding.optString("content"))
        val layer = finding.optString("layer").uppercase()
        if (content.isBlank() || layer !in findingLayers) return null
        val evidenceIds = validEvidenceIds(finding, yearMonth, layer, context)
        if (evidenceIds.isEmpty()) return null
        val findingId = hash("$entryId|$layer|$content")
        val entity = TimelineDarkLineFindingEntity(
            findingId, entryId, layer, content,
            if (layer == "INFERENCE") "PENDING" else "CONFIRMED",
            finding.optDouble("confidence", 0.5).coerceIn(0.0, 1.0).toFloat(),
        )
        return ParsedDarkLineFinding(entity, evidenceIds.map { TimelineDarkLineEvidenceEntity(findingId, it) }, evidenceIds)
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
        return postJsonResponse(url, authorization, payload, allowNotFound = false)
            ?: error("时间轴请求失败（HTTP 404）")
    }

    private suspend fun postJsonOrNullOnNotFound(url: String, authorization: String?, payload: JSONObject): JSONObject? =
        postJsonResponse(url, authorization, payload, allowNotFound = true)

    private suspend fun postJsonResponse(url: String, authorization: String?, payload: JSONObject, allowNotFound: Boolean): JSONObject? {
        val http = gateway.post(url, authorization, AiGateway.body(payload.toString()))
        val raw = (if (http.isSuccessful) http.body() else http.errorBody())?.string().orEmpty()
        if (allowNotFound && http.code() == 404) return null
        val response = runCatching { JSONObject(raw) }.getOrElse { error("AI 服务返回了无法解析的时间轴响应（HTTP ${http.code()}）") }
        if (!http.isSuccessful) error(response.optJSONObject("error")?.optString("message").orEmpty().ifBlank { "时间轴请求失败（HTTP ${http.code()}）" })
        return response
    }

    private fun strings(items: JSONArray?): List<String> = if (items == null) emptyList() else (0 until items.length()).mapNotNull { items.optString(it).takeIf(String::isNotBlank) }
    private fun jsonObjects(items: JSONArray?): List<JSONObject> = if (items == null) emptyList() else (0 until items.length()).mapNotNull(items::optJSONObject)
    private fun hash(value: String): String = MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
    private fun cleanNarrative(value: String): String = value
        .replace(Regex("(?i)\\b(?:FACT|OPINION|INFERENCE|EVIDENCE)\\s*[:：]?"), "")
        .replace(Regex("(?:事实层|观点层|推理层|证据层)\\s*[:：]?"), "")
        .replace(Regex("\\s{2,}"), " ")
        .trim()
}

private val monthlyTopics = setOf("自我成长", "情绪", "价值观", "关系", "工作", "阅读")
private val allowedFindingTopics = monthlyTopics + "其他"
private val findingLayers = setOf("FACT", "OPINION", "INFERENCE")
private val evidenceQualityLevels = setOf("LOW", "MEDIUM", "HIGH")
private fun TimelineEvidenceDescriptor.isUserExpression(): Boolean = authorType == "USER" && semanticType == "USER_EXPRESSION"
private fun normalizeSeconds(value: Long): Long = if (value > 10_000_000_000L) value / 1000 else value
private fun date(epochSeconds: Long, zoneId: ZoneId): String = Instant.ofEpochSecond(epochSeconds).atZone(zoneId).toLocalDate().toString()
