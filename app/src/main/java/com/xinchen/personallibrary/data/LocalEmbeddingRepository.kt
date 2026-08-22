package com.xinchen.personallibrary.data

import com.google.ai.edge.localagents.rag.models.EmbedData
import com.google.ai.edge.localagents.rag.models.EmbeddingRequest
import com.google.ai.edge.localagents.rag.models.GeckoEmbeddingModel
import com.xinchen.personallibrary.data.local.AnalysisChunkEntity
import com.xinchen.personallibrary.data.local.LibraryDao
import java.io.Closeable
import java.io.File
import java.util.Optional
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class LocalEmbeddingRepository(private val dao: LibraryDao) : Closeable {
    companion object {
        const val MODEL = "embeddinggemma-300m-local-v1"
        private const val BATCH_SIZE = 8
        private const val MAX_INPUT_CHARS = 200
    }

    private var engine: GeckoEmbeddingModel? = null
    private var loadedPaths: Pair<String, String>? = null
    val embeddedChunkCount: Flow<Int> = dao.observeEmbeddedChunkCount(MODEL)

    suspend fun embedAll(modelPath: String, tokenizerPath: String, onProgress: (Int) -> Unit) = withContext(Dispatchers.Default) {
        val embedder = load(modelPath, tokenizerPath)
        while (true) {
            val chunks = dao.getChunksNeedingEmbedding(MODEL, BATCH_SIZE)
            if (chunks.isEmpty()) return@withContext
            val vectors = embedder.getBatchEmbeddings(request(chunks.map { documentText(it) }, EmbedData.TaskType.RETRIEVAL_DOCUMENT)).get()
            require(vectors.size == chunks.size) { "本地模型返回数量与片段数量不一致" }
            chunks.zip(vectors).forEach { (chunk, values) ->
                check(dao.updateEmbedding(chunk.id, VectorCodec.encode(values.toFloatArray()), MODEL) == 1) {
                    "无法保存片段向量：id=${chunk.id}"
                }
            }
            onProgress(dao.getEmbeddedChunkCount(MODEL))
        }
    }

    suspend fun semanticSearch(modelPath: String, tokenizerPath: String, query: String, limit: Int = 20): List<SemanticHit> = withContext(Dispatchers.Default) {
        val queryVector = load(modelPath, tokenizerPath)
            .getEmbeddings(request(listOf(query.take(MAX_INPUT_CHARS)), EmbedData.TaskType.RETRIEVAL_QUERY)).get().toFloatArray()
        dao.getEmbeddedChunks(MODEL)
            .mapNotNull { chunk -> chunk.embedding?.let { bytes -> runCatching { SemanticHit(chunk, VectorCodec.cosineSimilarity(queryVector, VectorCodec.decode(bytes))) }.getOrNull() } }
            .sortedByDescending(SemanticHit::score)
            .take(limit)
    }

    private fun request(texts: List<String>, task: EmbedData.TaskType): EmbeddingRequest<String> =
        EmbeddingRequest.create(texts.map { EmbedData.create(it, task) })

    private fun documentText(chunk: AnalysisChunkEntity): String = buildString {
        if (chunk.bookTitle.isNotBlank()) append("书名：${chunk.bookTitle}\n")
        if (chunk.chapterTitle.isNotBlank()) append("章节：${chunk.chapterTitle}\n")
        append(chunk.content)
    }.take(MAX_INPUT_CHARS)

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
