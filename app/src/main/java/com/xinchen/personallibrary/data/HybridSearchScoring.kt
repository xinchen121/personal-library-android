package com.xinchen.personallibrary.data

import java.util.Locale

object HybridSearchScoring {
    fun combine(query: String, searchableText: String, semanticScore: Float): Float {
        val direct = directScore(query, searchableText)
        if (direct <= 0f) return semanticScore
        return maxOf(semanticScore, 0.65f + 0.35f * direct)
    }

    internal fun directScore(query: String, searchableText: String): Float {
        val normalizedQuery = normalize(query)
        val normalizedText = normalize(searchableText)
        if (normalizedQuery.isBlank() || normalizedText.isBlank()) return 0f
        if (normalizedText.contains(normalizedQuery)) return 1f
        val queryGrams = grams(normalizedQuery)
        if (queryGrams.isEmpty()) return 0f
        val coverage = queryGrams.intersect(grams(normalizedText)).size.toFloat() / queryGrams.size
        return coverage.takeIf { it >= 0.5f } ?: 0f
    }

    private fun normalize(value: String): String = value.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]"), "")
    private fun grams(value: String): Set<String> = when {
        value.length < 2 -> setOf(value)
        else -> (0 until value.length - 1).mapTo(hashSetOf()) { value.substring(it, it + 2) }
    }
}
