package com.xinchen.personallibrary.data

data class ToolMatch(val toolId: String, val confidence: Float, val reason: String)

object ToolRegistry {
    val definitions = listOf(
        ToolDefinition("get_library_stats", "图书馆统计", "精确统计书籍、笔记、划线、想法与个人记录", intent = ToolIntent.LIBRARY_COUNT, resultKind = ToolResultKind.LIBRARY_STATS),
        ToolDefinition("list_books", "列出书架", "按阅读进度和更新时间列出本地书籍", intent = ToolIntent.BOOK_LIST, resultKind = ToolResultKind.BOOK_LIST),
        ToolDefinition("get_book_stats", "单书统计", "读取指定书籍的进度和笔记数量", intent = ToolIntent.BOOK_COUNT),
        ToolDefinition("get_book_notes", "读取书籍笔记", "按书籍读取划线和用户想法", intent = ToolIntent.BOOK_NOTES),
        ToolDefinition("introduce_book", "个性化介绍书籍", "读取书籍简介、阅读进度和用户真实划线与想法，再生成故事概览、兴趣判断和克制的个性化反馈", intent = ToolIntent.INTRODUCE_BOOK, resultKind = ToolResultKind.BOOK_OVERVIEW, answerPolicy = ToolAnswerPolicy.MODEL_SYNTHESIS),
        ToolDefinition("search_book_context", "书籍作用域检索", "只在当前详情页书籍及其已确认关联书中检索；返回书名、章节位置和原文", intent = ToolIntent.BOOK_SEARCH),
        ToolDefinition("keyword_search", "关键词检索", "在本地原文、书名和章节中进行精确检索", intent = ToolIntent.KEYWORD_SEARCH),
        ToolDefinition("count_keyword_occurrences", "统计关键词次数", "精确统计关键词在原始笔记中的出现次数", intent = ToolIntent.KEYWORD_COUNT),
        ToolDefinition("semantic_search", "语义检索", "查找含义相关但措辞不同的本地内容"),
        ToolDefinition("get_long_term_profile", "读取长期画像", "读取综合画像及其形成依据", intent = ToolIntent.PROFILE_READ),
        ToolDefinition("search_conversations", "检索历史对话", "读取已经沉淀的对话摘要", intent = ToolIntent.CONVERSATION_SEARCH),
        ToolDefinition("get_timeline", "读取思想时间轴", "读取已经生成的思想阶段与变化", intent = ToolIntent.TIMELINE_READ),
        ToolDefinition("recommend_books", "读取当前个性化推荐", "只读取首页当前展示的最多三本推荐及其依据，不生成新批次", intent = ToolIntent.RECOMMEND_BOOKS, resultKind = ToolResultKind.RECOMMENDATION_LIST),
        ToolDefinition("refresh_recommendations", "更换个性化推荐", "明确收到换一批或刷新推荐后生成并保存新的首页推荐批次", ToolRisk.WRITE, ToolIntent.REFRESH_RECOMMENDATIONS, ToolResultKind.RECOMMENDATION_LIST),
        ToolDefinition("get_book_relations", "读取关联书籍", "读取当前或指定书籍的关联书籍、关联观点与证据限制", intent = ToolIntent.BOOK_RELATIONS),
        ToolDefinition("compare_books", "比较两本书", "比较两本指定书籍，或把当前详情页书籍与另一书籍进行共同点、互补点和冲突证据分析", intent = ToolIntent.COMPARE_BOOKS, answerPolicy = ToolAnswerPolicy.MODEL_SYNTHESIS),
        ToolDefinition("explain_recommendation", "解释推荐依据", "只读取当前首页推荐使用的阅读进度、主题和本地证据", intent = ToolIntent.EXPLAIN_RECOMMENDATION, resultKind = ToolResultKind.RECOMMENDATION_LIST, answerPolicy = ToolAnswerPolicy.MODEL_SYNTHESIS),
        ToolDefinition("sync_weread", "同步微信读书", "同步书架、划线和想法", ToolRisk.WRITE, ToolIntent.WRITE_ACTION),
        ToolDefinition("update_long_term_profile", "更新长期画像", "从新的个人证据更新长期画像", ToolRisk.WRITE, ToolIntent.WRITE_ACTION),
        ToolDefinition("generate_timeline", "生成思想时间轴", "重新分析并生成思想阶段", ToolRisk.WRITE, ToolIntent.WRITE_ACTION),
        ToolDefinition("rebuild_embeddings", "重建本地向量", "重新生成本地语义检索向量", ToolRisk.WRITE, ToolIntent.WRITE_ACTION),
        ToolDefinition("switch_ai_model", "切换 AI 模型", "在已配置的模型供应商之间切换", ToolRisk.WRITE, ToolIntent.WRITE_ACTION),
        ToolDefinition("resolve_citation", "打开引用证据", "读取回答引用的本地原始内容"),
        ToolDefinition("list_capabilities", "列出系统能力", "说明当前可以执行的工具", intent = ToolIntent.CAPABILITY),
    )

    private val dynamicExecutableIds = setOf(
        "get_library_stats", "list_books", "get_book_stats", "get_book_notes", "introduce_book", "search_book_context",
        "keyword_search", "count_keyword_occurrences", "get_long_term_profile",
        "search_conversations", "get_timeline", "list_capabilities",
        "recommend_books", "get_book_relations", "compare_books", "explain_recommendation",
    )
    val dynamicDefinitions: List<ToolDefinition>
        get() = definitions.filter { it.risk == ToolRisk.READ_ONLY && it.id in dynamicExecutableIds }

    fun match(input: String): ToolMatch? = when {
        listOf("你会什么", "能做什么", "有哪些工具", "功能有哪些").any(input::contains) -> ToolMatch("list_capabilities", .98f, "明确询问系统能力")
        else -> null
    }

    fun definition(toolId: String) = definitions.firstOrNull { it.id == toolId }
}
