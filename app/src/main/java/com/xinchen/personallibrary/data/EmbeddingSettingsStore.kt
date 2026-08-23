package com.xinchen.personallibrary.data

import android.content.Context
import com.xinchen.personallibrary.BuildConfig

class EmbeddingSettingsStore(private val context: Context) {
    private val preferences = context.getSharedPreferences("embedding_settings", Context.MODE_PRIVATE)
    fun getWorkerUrl(): String = preferences.getString("worker_url", BuildConfig.DEFAULT_WORKER_URL).orEmpty().ifBlank { BuildConfig.DEFAULT_WORKER_URL }
    fun saveWorkerUrl(value: String) = preferences.edit().putString("worker_url", value.trim().trimEnd('/')).apply()
    fun getAiModelId(): String = AiModels.find(preferences.getString("ai_model_id", AiModels.DEFAULT_ID).orEmpty()).id
    fun saveAiModelId(value: String) = preferences.edit().putString("ai_model_id", AiModels.find(value).id).apply()
    fun getModelPath(): String = preferences.getString("local_model_path", null)
        ?: context.filesDir.resolve("embedding/embeddinggemma.tflite").absolutePath
    fun getTokenizerPath(): String = preferences.getString("local_tokenizer_path", null)
        ?: context.filesDir.resolve("embedding/sentencepiece.model").absolutePath
    fun saveModelPath(value: String) = preferences.edit().putString("local_model_path", value).apply()
    fun saveTokenizerPath(value: String) = preferences.edit().putString("local_tokenizer_path", value).apply()
}
