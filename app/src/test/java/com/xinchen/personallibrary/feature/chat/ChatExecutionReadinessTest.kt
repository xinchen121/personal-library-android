package com.xinchen.personallibrary.feature.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatExecutionReadinessTest {
    @Test fun missing_assets_block_rag_before_search() = assertEquals(
        "请先在设置中导入本地 Embedding 模型",
        ChatExecutionReadiness.setupMessage(embeddingAssetsAvailable = false, embeddedChunkCount = 8),
    )

    @Test fun empty_embeddings_block_rag_after_assets_are_available() = assertEquals(
        "请先在设置中生成片段向量",
        ChatExecutionReadiness.setupMessage(embeddingAssetsAvailable = true, embeddedChunkCount = 0),
    )

    @Test fun ready_local_index_allows_rag_execution() = assertNull(
        ChatExecutionReadiness.setupMessage(embeddingAssetsAvailable = true, embeddedChunkCount = 1),
    )
}
