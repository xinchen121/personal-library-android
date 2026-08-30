package com.xinchen.personallibrary.data

import java.util.Locale

object RetrievalPolicy {
    const val RAW_LIMIT = 50
    const val RERANK_LIMIT = 12
    private const val ABSOLUTE_MIN_SCORE = 0.30f
    private const val MAX_DROP_FROM_BEST = 0.18f
    private const val MAX_PER_BOOK = 3
    private val layerLimits = mapOf("OPINION" to 8, "FACT" to 6, "INFERENCE" to 4, "PROFILE" to 6, "TOOL" to 4)

    fun candidates(hits: List<LayeredSemanticHit>): List<LayeredSemanticHit> {
        if (hits.isEmpty()) return emptyList()
        val threshold = maxOf(ABSOLUTE_MIN_SCORE, hits.maxOf { it.score } - MAX_DROP_FROM_BEST)
        val seen = mutableListOf<Set<String>>()
        val bookCounts = mutableMapOf<String, Int>()
        val layerCounts = mutableMapOf<String, Int>()
        return hits.asSequence()
            .filter { it.score >= threshold && it.status != "REJECTED" }
            .filter { hit ->
                val tokens = tokens(hit.content)
                val duplicate = seen.any { existing -> similarity(tokens, existing) >= 0.65f }
                if (!duplicate) seen += tokens
                !duplicate
            }
            .filter { hit ->
                val key = hit.bookTitle.trim()
                if (key.isBlank() || hit.ownerType == "PROFILE") true
                else if ((bookCounts[key] ?: 0) >= MAX_PER_BOOK) false
                else true.also { bookCounts[key] = (bookCounts[key] ?: 0) + 1 }
            }
            .filter { hit ->
                val bucket = if (hit.ownerType == "PROFILE") "PROFILE" else hit.layer.uppercase(Locale.ROOT)
                val limit = layerLimits[bucket] ?: 4
                if ((layerCounts[bucket] ?: 0) >= limit) false
                else true.also { layerCounts[bucket] = (layerCounts[bucket] ?: 0) + 1 }
            }
            .take(24)
            .toList()
    }

    fun fallbackSelection(candidates: List<LayeredSemanticHit>): List<LayeredSemanticHit> =
        candidates.sortedWith(compareByDescending<LayeredSemanticHit> { evidencePriority(it) }.thenByDescending { it.score })
            .take(RERANK_LIMIT)
            .sortedByDescending { it.score }

    private fun evidencePriority(hit: LayeredSemanticHit): Int = when {
        hit.ownerType == "PROFILE" -> 2
        hit.layer == "TOOL" -> 2
        hit.layer == "OPINION" -> 4
        hit.layer == "FACT" -> 3
        hit.layer == "TIMELINE" -> 3
        else -> 1
    }

    private fun tokens(content: String): Set<String> {
        val normalized = content.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]"), "")
        if (normalized.length < 3) return setOf(normalized)
        return (0..normalized.length - 3).mapTo(hashSetOf()) { normalized.substring(it, it + 3) }
    }

    private fun similarity(left: Set<String>, right: Set<String>): Float {
        if (left.isEmpty() || right.isEmpty()) return 0f
        val intersection = left.intersect(right).size.toFloat()
        val jaccard = intersection / left.union(right).size
        val containment = intersection / minOf(left.size, right.size)
        return maxOf(jaccard, containment)
    }
}
