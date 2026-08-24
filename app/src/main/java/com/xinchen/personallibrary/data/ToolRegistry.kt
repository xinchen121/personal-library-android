package com.xinchen.personallibrary.data

data class ToolMatch(val toolId: String, val confidence: Float, val reason: String)
data class ToolExecutionResult(val toolId: String, val content: String, val changedState: Boolean = false)

object ToolRegistry {
    fun match(input: String): ToolMatch? = when {
        listOf("你会什么", "能做什么", "有哪些工具", "功能有哪些").any(input::contains) -> ToolMatch("list_capabilities", .98f, "明确询问系统能力")
        else -> null
    }

    fun execute(toolId: String): ToolExecutionResult = when (toolId) {
        "list_capabilities" -> ToolExecutionResult(toolId, ToolKnowledgeCatalog.entries.joinToString("\n") { "• ${it.name}：${it.description.lineSequence().first().removePrefix("用途：")}" })
        else -> ToolExecutionResult(toolId, "当前版本还不能执行这个工具。")
    }
}
