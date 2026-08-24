package com.xinchen.personallibrary.data

data class ContextMessage(val role: String, val content: String)
data class AssembledContext(
    val evidence: List<LayeredSemanticHit>,
    val profiles: List<LayeredSemanticHit>,
    val recentMessages: List<ContextMessage>,
    val historySummary: String,
    val estimatedChars: Int,
)

object ContextAssembler {
    private const val TOTAL_BUDGET = 12_000
    private const val EVIDENCE_BUDGET = 6_000
    private const val PROFILE_BUDGET = 2_000
    private const val RECENT_BUDGET = 3_000
    private const val ITEM_LIMIT = 1_200

    fun assemble(hits: List<LayeredSemanticHit>, messages: List<ContextMessage>): AssembledContext {
        val evidence = takeWithin(hits.filter { it.ownerType != "PROFILE" }, EVIDENCE_BUDGET) { it.content }
        val profiles = takeWithin(hits.filter { it.ownerType == "PROFILE" && it.status != "REJECTED" }, PROFILE_BUDGET) { it.content }
        val recentReversed = mutableListOf<ContextMessage>()
        var recentSize = 0
        for (message in messages.asReversed()) {
            if (recentReversed.size >= 12) break
            val content = message.content.take(ITEM_LIMIT)
            if (recentSize + content.length > RECENT_BUDGET) break
            recentReversed += message.copy(content = content)
            recentSize += content.length
        }
        val recent = recentReversed.asReversed()
        val omitted = messages.dropLast(recent.size)
        val rawHistorySummary = omitted.takeLast(12).joinToString("\n") { message ->
            "${if (message.role.equals("USER", true)) "用户" else "助手"}：${message.content.take(160)}"
        }
        val used = evidence.sumOf { it.content.length } + profiles.sumOf { it.content.length } + recent.sumOf { it.content.length }
        val historySummary = rawHistorySummary.take((TOTAL_BUDGET - used).coerceIn(0, 1_000))
        val total = used + historySummary.length
        return AssembledContext(evidence, profiles, recent, historySummary, total)
    }

    private fun <T> takeWithin(items: List<T>, budget: Int, content: (T) -> String): List<T> {
        var used = 0
        return items.takeWhile { item ->
            val size = content(item).length.coerceAtMost(ITEM_LIMIT)
            (used + size <= budget).also { if (it) used += size }
        }
    }
}
