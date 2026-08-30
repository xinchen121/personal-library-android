package com.xinchen.personallibrary.data

import com.google.ai.edge.localagents.rag.models.EmbedData
import com.google.ai.edge.localagents.rag.models.EmbeddingRequest
import com.google.ai.edge.localagents.rag.models.GeckoEmbeddingModel
import com.xinchen.personallibrary.infrastructure.local.EmbeddingRecordEntity
import com.xinchen.personallibrary.infrastructure.local.EmbeddingTarget
import com.xinchen.personallibrary.infrastructure.local.LibraryDao
import java.io.Closeable
import java.io.File
import java.util.Optional
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

data class LayeredSemanticHit(
    val ownerType: String,
    val ownerId: String,
    val content: String,
    val bookTitle: String,
    val chapterTitle: String,
    val layer: String,
    val status: String,
    val score: Float,
    val bookId: String = "",
)

class LocalEmbeddingRepository(private val dao: LibraryDao) : Closeable {
    companion object {
        const val MODEL = "embeddinggemma-300m-local-v1"
        private const val BATCH_SIZE = 8
        private const val MAX_INPUT_CHARS = 200
    }

    private var engine: GeckoEmbeddingModel? = null
    private var loadedPaths: Pair<String, String>? = null
    val embeddedChunkCount: Flow<Int> = dao.observeLayeredEmbeddingCount(MODEL)

    suspend fun embedAll(modelPath: String, tokenizerPath: String, onProgress: (Int) -> Unit) = withContext(Dispatchers.Default) {
        val embedder = load(modelPath, tokenizerPath)
        while (true) {
            val targets = dao.getTargetsNeedingEmbedding(MODEL, BATCH_SIZE)
            if (targets.isEmpty()) return@withContext
            val vectors = embedder.getBatchEmbeddings(request(targets.map { documentText(it) }, EmbedData.TaskType.RETRIEVAL_DOCUMENT)).get()
            require(vectors.size == targets.size) { "本地模型返回数量与片段数量不一致" }
            targets.zip(vectors).forEach { (target, values) ->
                val vector = values.toFloatArray()
                dao.upsertEmbedding(EmbeddingRecordEntity(target.ownerType, target.ownerId, MODEL, vector.size, target.contentHash, VectorCodec.encode(vector)))
            }
            onProgress(dao.getLayeredEmbeddingCount(MODEL))
        }
    }

    suspend fun semanticSearch(modelPath: String, tokenizerPath: String, query: String, limit: Int = 20): List<LayeredSemanticHit> = withContext(Dispatchers.Default) {
        val queryVector = load(modelPath, tokenizerPath)
            .getEmbeddings(request(listOf(query.take(MAX_INPUT_CHARS)), EmbedData.TaskType.RETRIEVAL_QUERY)).get().toFloatArray()
        dao.getEmbeddedSearchItems(MODEL)
            .mapNotNull { item -> runCatching {
                val semanticScore = VectorCodec.cosineSimilarity(queryVector, VectorCodec.decode(item.vector))
                val searchableText = listOf(item.bookTitle, item.chapterTitle, item.content).filter(String::isNotBlank).joinToString("\n")
                LayeredSemanticHit(item.ownerType, item.ownerId, item.content, item.bookTitle, item.chapterTitle, item.layer, item.status, HybridSearchScoring.combine(query, searchableText, semanticScore), item.bookId)
            }.getOrNull() }
            .sortedByDescending(LayeredSemanticHit::score)
            .take(limit)
    }

    private fun request(texts: List<String>, task: EmbedData.TaskType): EmbeddingRequest<String> =
        EmbeddingRequest.create(texts.map { EmbedData.create(it, task) })

    private fun documentText(target: EmbeddingTarget): String {
        val metadata = listOf(target.bookTitle, target.chapterTitle).filter(String::isNotBlank).joinToString("·").take(30)
        val contentBudget = MAX_INPUT_CHARS - metadata.length - if (metadata.isBlank()) 0 else 1
        return buildString {
            append(target.content.take(contentBudget))
            if (metadata.isNotBlank()) append('\n').append(metadata)
        }
    }

    private fun load(modelPath: String, tokenizerPath: String): GeckoEmbeddingModel {
        require(File(modelPath).isFile && File(tokenizerPath).isFile) { "本地模型文件不完整，请重新导入" }
        val paths = modelPath to tokenizerPath
        if (engine == null || loadedPaths != paths) {
            engine = GeckoEmbeddingModel(modelPath, Optional.of(tokenizerPath), false)
            loadedPaths = paths
        }
        return engine!!
    }

    override fun close() {
        engine = null
        loadedPaths = null
    }
}
