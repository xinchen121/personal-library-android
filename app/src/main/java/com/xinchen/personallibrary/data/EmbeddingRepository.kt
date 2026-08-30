package com.xinchen.personallibrary.data

import com.xinchen.personallibrary.infrastructure.local.AnalysisChunkEntity
import com.xinchen.personallibrary.infrastructure.local.LibraryDao
import com.xinchen.personallibrary.infrastructure.ai.EmbeddingGateway
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject

data class SemanticHit(val chunk: AnalysisChunkEntity, val score: Float)

class EmbeddingRepository(
    private val dao: LibraryDao,
    private val gateway: EmbeddingGateway,
) {
    companion object {
        const val MODEL = "text-embedding-3-small"
        private const val BATCH_SIZE = 32
    }

    val embeddedChunkCount: Flow<Int> = dao.observeEmbeddedChunkCount(MODEL)

    suspend fun embedAll(workerUrl: String, onProgress: (Int) -> Unit) {
        val endpoint = endpoint(workerUrl)
        while (true) {
            val chunks = dao.getChunksNeedingEmbedding(MODEL, BATCH_SIZE)
            if (chunks.isEmpty()) return
            val response = request(endpoint, chunks.map(AnalysisChunkEntity::content))
            require(response.vectors.size == chunks.size) { "Embedding 返回数量与请求数量不一致" }
            chunks.zip(response.vectors).forEach { (chunk, vector) ->
                require(vector.isNotEmpty()) { "Embedding 返回了空向量" }
                dao.updateEmbedding(chunk.id, VectorCodec.encode(vector), response.model)
            }
            onProgress(chunks.size)
        }
    }

    suspend fun semanticSearch(workerUrl: String, query: String, limit: Int = 20): List<SemanticHit> {
        val response = request(endpoint(workerUrl), listOf(query))
        val queryVector = response.vectors.singleOrNull() ?: error("没有收到查询向量")
        return dao.getEmbeddedChunks(response.model)
            .mapNotNull { chunk ->
                val bytes = chunk.embedding ?: return@mapNotNull null
                runCatching { SemanticHit(chunk, VectorCodec.cosineSimilarity(queryVector, VectorCodec.decode(bytes))) }.getOrNull()
            }
            .sortedByDescending(SemanticHit::score)
            .take(limit)
    }

    private suspend fun request(endpoint: String, inputs: List<String>): EmbeddingResponse {
        val json = JSONObject(gateway.createEmbeddings(endpoint, EmbeddingGateway.body(inputs)).string())
        if (json.has("error")) error(json.optJSONObject("error")?.optString("message") ?: json.optString("error"))
        val model = json.optString("model", MODEL)
        val array = json.optJSONArray("embeddings") ?: error("Embedding 服务返回格式无效")
        val vectors = buildList {
            for (index in 0 until array.length()) {
                val values = array.getJSONArray(index)
                add(FloatArray(values.length()) { valueIndex -> values.getDouble(valueIndex).toFloat() })
            }
        }
        return EmbeddingResponse(model, vectors)
    }

    private fun endpoint(workerUrl: String): String {
        val base = workerUrl.trim().trimEnd('/')
        require(base.startsWith("https://") || base.startsWith("http://10.0.2.2")) { "请输入 HTTPS Worker 地址" }
        return "$base/v1/embeddings"
    }

    private data class EmbeddingResponse(val model: String, val vectors: List<FloatArray>)
}
