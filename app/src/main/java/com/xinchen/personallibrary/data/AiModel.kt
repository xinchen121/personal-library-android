package com.xinchen.personallibrary.data

data class AiModel(
    val id: String,
    val displayName: String,
    val modelName: String,
    val endpoint: String,
    val protocol: String = "openai",
)

object AiModels {
    const val DEFAULT_ID = "xiaomi"
    val all = listOf(
        AiModel("xiaomi", "小米 MiMo", "mimo-v2.5-pro", "https://api.xiaomimimo.com/v1/chat/completions"),
        AiModel("deepseek", "DeepSeek", "deepseek-v4-flash", "https://api.deepseek.com/chat/completions"),
        AiModel("glm", "智谱 GLM", "glm-5.2", "https://open.bigmodel.cn/api/paas/v4/chat/completions"),
        AiModel("openai", "OpenAI GPT", "gpt-5.2", "https://api.openai.com/v1/chat/completions"),
        AiModel("claude", "Anthropic Claude", "claude-sonnet-4-20250514", "https://api.anthropic.com/v1/messages", "anthropic"),
    )
    fun find(id: String): AiModel = all.find { it.id == id } ?: all.first()
}
