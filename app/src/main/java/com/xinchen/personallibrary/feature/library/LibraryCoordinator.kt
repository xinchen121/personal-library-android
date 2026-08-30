package com.xinchen.personallibrary.feature.library

import com.xinchen.personallibrary.data.EmbeddingSettingsStore
import com.xinchen.personallibrary.data.LibraryRepository
import com.xinchen.personallibrary.data.LocalEmbeddingRepository
import com.xinchen.personallibrary.data.SyncResult
import com.xinchen.personallibrary.infrastructure.security.ApiKeyStore
import java.io.File

/** Business operations for importing, syncing, indexing, and local embedding. */
class LibraryCoordinator(
    private val libraryRepository: LibraryRepository,
    private val localEmbeddingRepository: LocalEmbeddingRepository,
    private val apiKeyStore: ApiKeyStore,
    private val embeddingSettings: EmbeddingSettingsStore,
) {
    fun hasWeReadKey(): Boolean = apiKeyStore.getWeReadKey() != null

    suspend fun connectWeRead(apiKey: String) {
        libraryRepository.testWeReadConnection(apiKey)
        apiKeyStore.saveWeReadKey(apiKey)
    }

    fun disconnectWeRead() = apiKeyStore.clearWeReadKey()

    suspend fun syncWeRead(): SyncResult {
        val key = requireNotNull(apiKeyStore.getWeReadKey()) { "请先连接微信读书" }
        return libraryRepository.syncWeRead(key)
    }

    suspend fun addThought(content: String, source: String, mood: String) =
        libraryRepository.addThought(content, source, mood)

    suspend fun importBook(uri: String, title: String) = libraryRepository.addLocalBook(uri, title)

    suspend fun rebuildAnalysisIndex(): Int = libraryRepository.rebuildAnalysisIndex()

    suspend fun searchAnalysis(query: String) = libraryRepository.searchAnalysis(query)

    fun hasLocalEmbeddingAssets(): Boolean =
        File(embeddingSettings.getModelPath()).isFile && File(embeddingSettings.getTokenizerPath()).isFile

    suspend fun rebuildEmbeddings(onProgress: (Int) -> Unit) {
        require(hasLocalEmbeddingAssets()) { "请先导入本地模型和分词器" }
        localEmbeddingRepository.embedAll(embeddingSettings.getModelPath(), embeddingSettings.getTokenizerPath(), onProgress)
    }
}
