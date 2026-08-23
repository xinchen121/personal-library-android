package com.xinchen.personallibrary.data

data class AiModel(val id: String, val displayName: String, val modelName: String)

object AiModels {
    const val DEFAULT_ID = "xiaomi"
    val all = listOf(
        AiModel("xiaomi", "小米 MiMo", "mimo-v2.5-pro"),
        AiModel("deepseek", "DeepSeek", "deepseek-v4-flash"),
    )
    fun find(id: String): AiModel = all.find { it.id == id } ?: all.first()
}
