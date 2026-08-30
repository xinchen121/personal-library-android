package com.xinchen.personallibrary.data

enum class ChatRoute { TEMPLATE, DIRECT_SEARCH, TOOL, GENERAL_MODEL, AGENT, RAG }

data class RouteDecision(val route: ChatRoute, val confidence: Float, val reason: String, val toolId: String? = null)

object ChatRouter {
    private val memoryCues = listOf("上次", "之前", "最近", "记得", "我是不是", "我的", "变化")
    private val actionCues = listOf("同步", "切换", "打开", "删除", "结束", "更新", "生成", "帮我")
    private val greetings = setOf("你好", "您好", "嗨", "哈喽", "hi", "hello", "早上好", "早安", "下午好", "晚上好", "晚安")
    private val greetingPattern = Regex("^(你好|您好|嗨|哈喽|hi|hello|早上好|早安|下午好|晚上好|晚安)(呀|啊|哈|啦|哦|哟|喽|咯)?$")
    private val personalCues = listOf("我", "我的", "书架", "笔记", "划线", "画像", "时间轴", "上次", "之前", "本地", "知识库")
    private val obviousGeneralCues = listOf("是什么", "什么意思", "怎么定义", "请翻译", "翻译成", "谁发明", "谁提出", "公式", "定律", "什么是", "什么叫", "怎么理解", "简述", "解释一下")

    fun decide(input: String): RouteDecision {
        val text = input.trim()
        val normalized = text.lowercase().replace(Regex("[！!。,.，？?~～\\s]"), "")
        val hasContextCue = (memoryCues + actionCues).any(text::contains)
        if (!hasContextCue && (normalized in greetings || greetingPattern.matches(normalized))) return RouteDecision(ChatRoute.TEMPLATE, .99f, "高置信度纯问候")
        AgentPlanner.plan(text)?.let { plan ->
            val call = plan.calls.first()
            return RouteDecision(ChatRoute.TOOL, .96f, plan.reason, call.toolId)
        }
        if (personalCues.none(text::contains) && obviousGeneralCues.any(text::contains)) {
            return RouteDecision(ChatRoute.GENERAL_MODEL, .94f, "明显的一般知识问题，不读取个人知识库")
        }
        val genericMethod = Regex("(常见|一般|通用)(的)?(方法|办法|技巧)").containsMatchIn(text)
        val personalHowTo = personalCues.any(text::contains) && Regex("怎么做|如何做").containsMatchIn(text)
        if ((genericMethod || (personalCues.none(text::contains) && Regex("怎么做|如何做").containsMatchIn(text))) && !personalHowTo) {
            return RouteDecision(ChatRoute.GENERAL_MODEL, .88f, "询问通用方法技巧，不需要个人数据")
        }
        val recordRecallCue = listOf("记录", "记过", "记了", "想过", "写过", "看到过", "学到过", "提到过", "聊过").any(text::contains)
        if (personalCues.any(text::contains) && recordRecallCue && Regex("(哪些|什么|有没有|吗|了哪些)").containsMatchIn(text)) {
            return RouteDecision(ChatRoute.RAG, .86f, "召回本人过往记录，走语义检索")
        }
        return RouteDecision(ChatRoute.AGENT, .70f, "交给动态 Planner 判断通用模型、个人检索或只读工具")
    }

    fun removeConversationEchoes(query: String, hits: List<LayeredSemanticHit>): List<LayeredSemanticHit> {
        fun normalized(value: String) = value.lowercase().replace(Regex("[！!。,.，？?~～：:\\s]"), "")
        val queryKey = normalized(query)
        return hits.filterNot { hit ->
            hit.bookTitle.replace(" ", "").contains("AI对话", ignoreCase = true) && normalized(hit.content) == queryKey
        }
    }

    fun afterRetrieval(query: String, hits: List<LayeredSemanticHit>): RouteDecision {
        if (hits.isEmpty()) return RouteDecision(ChatRoute.RAG, .55f, "没有高置信度直接结果")
        val first = hits[0].score
        val second = hits.getOrNull(1)?.score ?: 0f
        val asksForSynthesis = listOf("为什么", "如何", "总结", "比较", "分析", "建议", "变化", "关系").any(query::contains)
        return if (!asksForSynthesis && first >= .88f && first - second >= .08f)
            RouteDecision(ChatRoute.DIRECT_SEARCH, first, "唯一高置信度本地结果")
        else RouteDecision(ChatRoute.RAG, first, "需要综合多条证据或解释")
    }
}
