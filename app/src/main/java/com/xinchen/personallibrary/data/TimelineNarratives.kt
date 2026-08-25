package com.xinchen.personallibrary.data

data class TimelineTopicStory(
    val dateRange: String,
    val title: String,
    val overview: String,
)

object TimelineNarratives {
    fun periodNarrative(period: TimelinePeriod): String = clean(period.userNarrative).ifBlank {
        listOf(clean(period.dominantState), clean(period.summary))
            .filter(String::isNotBlank)
            .distinct()
            .joinToString("。")
            .let { if (it.isBlank() || it.endsWith("。")) it else "$it。" }
    }

    fun transition(period: TimelinePeriod, previous: TimelinePeriod?): String {
        clean(period.changeFromPrevious).takeIf(String::isNotBlank)?.let { return it }
        if (previous == null) return "这是当前记录中能够辨认出的起点，后续月份会以它作为参照。"
        return "相较上一个有记录的月份“${previous.title}”，本月的关注重心逐渐转向“${period.title}”。"
    }

    fun topicStory(topics: Set<String>, periods: List<TimelinePeriod>): TimelineTopicStory? {
        val matched = periods.filter { period ->
            period.topics.any { it in topics } || period.findings.any { it.topic in topics || it.topic == "其他" }
        }.sortedBy(TimelinePeriod::startDate)
        if (matched.isEmpty()) return null
        val first = matched.first()
        val last = matched.last()
        val range = if (first.startDate == last.endDate) first.startDate else "${first.startDate} — ${last.endDate}"
        val title = if (matched.size == 1) "这个月，你如何看待${topics.joinToString("与")}" else "从“${first.title}”走到“${last.title}”"
        val overview = if (matched.size == 1) {
            periodNarrative(first)
        } else {
            clean(last.changeFromPrevious).ifBlank {
                "最初的重点是${clean(first.dominantState)}，后来逐渐转向${clean(last.dominantState)}。${periodNarrative(last)}"
            }
        }
        return TimelineTopicStory(range, title, overview)
    }

    fun reasons(period: TimelinePeriod, topics: Set<String> = emptySet()): List<TimelineFinding> {
        val matched = period.findings.filter { topics.isEmpty() || it.topic in topics || it.topic == "其他" }
        return matched.sortedWith(compareBy<TimelineFinding> { layerOrder(it.layer) }.thenByDescending { it.confidence })
    }

    fun reasonNote(finding: TimelineFinding): String = when (finding.layer) {
        "INFERENCE" -> "这是结合现有记录得到的一种谨慎解释，不是对你的定论。"
        else -> finding.evidence.firstOrNull()?.let { listOf(it.date, it.source).filter(String::isNotBlank).joinToString(" · ") }
            .orEmpty().ifBlank { "来自你在这个月份留下的记录。" }
    }

    private fun layerOrder(layer: String): Int = when (layer) {
        "OPINION" -> 0
        "FACT" -> 1
        else -> 2
    }

    private fun clean(value: String): String = value
        .replace(Regex("(?i)\\b(?:FACT|OPINION|INFERENCE|EVIDENCE)\\s*[:：]?"), "")
        .replace(Regex("(?:事实层|观点层|推理层|证据层)\\s*[:：]?"), "")
        .replace(Regex("\\s{2,}"), " ")
        .trim()
}
