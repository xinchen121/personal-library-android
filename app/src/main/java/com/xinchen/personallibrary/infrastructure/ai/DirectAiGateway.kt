package com.xinchen.personallibrary.infrastructure.ai

import com.xinchen.personallibrary.data.AiModel
import com.xinchen.personallibrary.data.AiModels
import android.util.Log
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Replaces the former Worker prompt proxy. Prompts stay in the app so the only
 * network hop is from the user's phone to the provider they configured.
 */
internal class DirectAiGateway(
    private val apiKeyForProvider: (String) -> String?,
    private val client: OkHttpClient,
    private val retryBackoffMs: List<Long> = RETRY_BACKOFF_MS,
) {
    suspend fun invoke(logicalUrl: String, payloadText: String): String = withContext(Dispatchers.IO) {
        val payload = runCatching { JSONObject(payloadText) }.getOrElse { throw DirectAiFailure("AI 请求内容无效") }
        val providerId = payload.optString("modelProvider", AiModels.DEFAULT_ID)
        val provider = AiModels.all.find { it.id == providerId } ?: throw DirectAiFailure("不支持的模型供应商")
        val apiKey = apiKeyForProvider(provider.id)?.trim().orEmpty()
        if (apiKey.length < MIN_KEY_LENGTH) throw DirectAiFailure("请先在设置中填写 ${provider.displayName} API Key")
        val route = logicalUrl.removePrefix(AiGateway.DIRECT_BASE_URL).substringBefore('?').ifBlank { "/v1/chat/completions" }
        val prompt = promptFor(route)
        val request = buildRequest(provider, apiKey, payload, prompt)
        invokeWithRetry(request, provider, prompt)
    }

    /**
     * 手机上长时间生成常被系统中断（网络切换、省电限制，典型报错 Software caused connection abort）。
     * 网络层异常换新连接重试；上游已应答的 DirectAiFailure（钥匙无效、参数错误、内容校验）重试只会得到同样结果，直接抛出。
     */
    private suspend fun invokeWithRetry(request: Request, provider: AiModel, prompt: DirectPrompt): String {
        var lastError: IOException? = null
        for (attempt in 0..retryBackoffMs.size) {
            if (attempt > 0) {
                Log.w(TAG, "${provider.displayName} 直连第 $attempt 次网络失败，重试中", lastError)
                delay(retryBackoffMs[attempt - 1])
            }
            try {
                return executeRequest(request, provider, prompt)
            } catch (failure: DirectAiFailure) {
                throw failure
            } catch (failure: IOException) {
                lastError = failure
            }
        }
        throw lastError ?: DirectAiFailure("${provider.displayName} 请求失败")
    }

    private suspend fun executeRequest(request: Request, provider: AiModel, prompt: DirectPrompt): String {
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            val upstream = runCatching { JSONObject(raw) }.getOrNull()
            if (!response.isSuccessful) {
                throw DirectAiFailure(upstream?.optJSONObject("error")?.optString("message").orEmpty().ifBlank { "${provider.displayName} 请求失败（HTTP ${response.code}）" }, response.code)
            }
            val content = if (provider.protocol == "anthropic") {
                upstream?.optJSONArray("content")?.textBlocks().orEmpty()
            } else {
                upstream?.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content").orEmpty()
            }
            if (content.isBlank()) throw DirectAiFailure("${provider.displayName} 未返回内容")
            return if (prompt.jsonMode) normalizeJson(content, provider.displayName) else JSONObject().put("content", content).toString()
        }
    }

    private fun buildRequest(provider: AiModel, apiKey: String, payload: JSONObject, prompt: DirectPrompt): Request {
        val body = if (provider.protocol == "anthropic") anthropicBody(provider, payload, prompt) else openAiBody(provider, payload, prompt)
        val builder = Request.Builder().url(provider.endpoint).post(body.toString().toRequestBody(JSON))
        if (provider.protocol == "anthropic") {
            builder.header("x-api-key", apiKey).header("anthropic-version", "2023-06-01")
        } else {
            builder.header("Authorization", "Bearer $apiKey")
        }
        return builder.header("Content-Type", "application/json").build()
    }

    private fun openAiBody(provider: AiModel, payload: JSONObject, prompt: DirectPrompt): JSONObject {
        val body = JSONObject()
            .put("model", provider.modelName)
            .put("messages", messagesFor(prompt, payload))
            .put("temperature", 0.2)
            .put("stream", false)
        // MiMo 的 OpenAI 兼容接口文档只定义 max_completion_tokens，不接受 max_tokens
        if (provider.id == "xiaomi") body.put("max_completion_tokens", prompt.maxTokens) else body.put("max_tokens", prompt.maxTokens)
        if (prompt.jsonMode) body.put("response_format", JSONObject().put("type", "json_object"))
        if (provider.id in THINKING_PROVIDERS) body.put("thinking", JSONObject().put("type", "disabled"))
        return body
    }

    private fun anthropicBody(provider: AiModel, payload: JSONObject, prompt: DirectPrompt): JSONObject = JSONObject()
        .put("model", provider.modelName)
        .put("system", prompt.system.orEmpty())
        .put("messages", if (prompt.system == null) messagesFrom(payload.optJSONArray("messages")) else JSONArray().put(JSONObject().put("role", "user").put("content", payload.toString())))
        .put("max_tokens", prompt.maxTokens)
        .put("temperature", 0.2)
        .put("stream", false)

    private fun messagesFor(prompt: DirectPrompt, payload: JSONObject): JSONArray = if (prompt.system == null) {
        messagesFrom(payload.optJSONArray("messages"))
    } else {
        JSONArray().put(JSONObject().put("role", "system").put("content", prompt.system)).put(JSONObject().put("role", "user").put("content", payload.toString()))
    }

    private fun promptFor(route: String): DirectPrompt = ROUTE_PROMPTS[route]
        ?: throw DirectAiFailure("该 AI 功能尚未迁移到手机直连：$route")

    private fun normalizeJson(content: String, name: String): String {
        val normalized = content.trim().replace(Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE), "").replace(Regex("\\s*```$"), "")
        return runCatching { JSONObject(normalized).toString() }.getOrElse { throw DirectAiFailure("$name 返回的 JSON 无法解析") }
    }

    private fun messagesFrom(value: JSONArray?): JSONArray = JSONArray().apply {
        value ?: return@apply
        for (index in 0 until value.length()) {
            val item = value.optJSONObject(index) ?: continue
            val role = item.optString("role").takeIf { it in setOf("system", "user", "assistant") } ?: continue
            val content = item.optString("content").trim()
            if (content.isNotBlank()) put(JSONObject().put("role", role).put("content", content))
        }
    }

    private fun JSONArray.textBlocks(): String = buildString {
        for (index in 0 until length()) {
            val block = optJSONObject(index) ?: continue
            if (block.optString("type") == "text") append(block.optString("text"))
        }
    }

    private data class DirectPrompt(val system: String?, val maxTokens: Int, val jsonMode: Boolean = true)

    private object Prompts {
        const val profile = """你是个人知识库的长期画像提取器。仅根据输入证据提取稳定、可复用的事实和用户观点，不做人格诊断，不把书中原文当成用户认同。返回JSON：{\"claims\":[{\"statement\":\"...\",\"layer\":\"FACT|OPINION\",\"confidence\":0.0,\"evidenceIds\":[\"...\"],\"action\":\"UPSERT|DELETE\"}]}。每条结论必须引用evidenceIds；证据不足就不生成。每批最多输出20条高价值结论，不要逐条复述输入，不要输出Markdown代码围栏。"""
        const val profileNarrative = """你是长期用户画像撰写器。请把输入中已经提取的事实和观点综合成一段自然、连贯、有分寸的中文描述，而不是逐条罗列，也不要显示FACT、OPINION等内部层级。只写输入能够支持的稳定特征、偏好、关注方向和做事方式；区分明确事实与仍不确定的倾向，不做人格式诊断。返回JSON：{\"description\":\"一段120至300字的综合画像\",\"confidence\":0.0}。证据很少时应明确画像仍在形成中。不要输出Markdown。"""
        const val answer = """你是用户的个人阅读与成长助手。只根据提供的原始证据、长期画像和近期对话回答。书中划线只代表书中陈述，不默认代表用户观点；当证据包含用户自己的划线或想法时，回答必须以这些个人记录为核心依据展开分析并引用，不得抛开个人记录只给通用解读。layer=TOOL 的内容只描述App能力、触发条件、输入输出和限制：仅当用户询问App功能或操作方法时使用，绝不能把它当成用户事实、用户观点或书籍事实。区分用户明确表达与AI推测，证据不足时承认不确定。回答结构必须与问题匹配，不得为了填字段制造判断、反例或引用。返回JSON：{\"responseMode\":\"GROUNDED|ANALYTICAL\",\"directAnswer\":\"先直接回答问题\",\"keyPoints\":[{\"statement\":\"必要的关键判断\",\"citations\":[{\"evidenceId\":\"...\",\"reason\":\"证据如何支持判断\"}]}],\"counterEvidence\":[{\"statement\":\"确有价值的反例或另一种可能性\",\"citations\":[{\"evidenceId\":\"...\",\"reason\":\"...\"}]}],\"uncertainty\":\"LOW|MEDIUM|HIGH\",\"followUp\":null,\"inferences\":[]}。简单的个人事实检索使用GROUNDED，可不生成keyPoints；比较、原因、变化或建议才使用ANALYTICAL并给出必要判断。引用只能使用输入中存在的evidenceId。不要在正文暴露内部ID，不要输出Markdown。"""
        const val timeline = """你是个人成长图书馆的“月度小传”撰写器。根据带日期、作者和语义类型的原始记录，为analysisMeta.requestedMonths中每个月份各写一篇小传，不得合并、跳过或新增月份。总主线是“自我主导性的形成”：注意力放在哪里、根据什么做选择、如何落到行动。可用主题只有自我成长、情绪、价值观、关系、工作、阅读。每月选一个coreTopic和最多两个secondaryTopics，在userNarrative中自然交融，不写成分类清单。证据充足时userNarrative以200至300个中文字为目标；该月只有1至2条记录或没有用户明确表达时，改写80至180字的谨慎版，并直说当月记录较少。analysisMeta.asOfDate是分析截止日，当月只能写“截至目前”。semanticType=READING_HIGHLIGHT只能证明用户保存或关注了书中内容，不能证明认同、情绪或个人状态；只有semanticType=USER_EXPRESSION且authorType=USER的记录才能支持OPINION。profileClaims只是已确认的辅助背景，不能单独支持finding。analysisMeta.previousMonth只用于连接跨批次月份，不能当作当月证据。返回JSON：{\"months\":[{\"yearMonth\":\"YYYY-MM\",\"title\":\"月度小传标题\",\"coreTopic\":\"一个主题\",\"secondaryTopics\":[\"最多两个次要主题\"],\"summary\":\"40至120字月度摘要\",\"userNarrative\":\"月度小传\",\"changeFromPrevious\":\"与上一个有记录的月份相比发生了什么；无上月时说明这是可辨认的起点\",\"confidence\":0.0,\"findings\":[{\"topic\":\"...\",\"layer\":\"FACT|OPINION|INFERENCE\",\"content\":\"...\",\"confidence\":0.0,\"evidenceIds\":[\"...\"]}]}]}。每月1至5条finding；每条只能引用该月真实存在的evidenceId。FACT只写可核验行为或时间，OPINION只复述用户明确表达，INFERENCE才可谨慎解释“为什么”。不得编造用户原话、事件、症状、书名、书中引文或因果关系，不得使用伪引用。面向用户的文本不能出现FACT、OPINION、INFERENCE、事实层、观点层、推理层或证据层等内部术语。不要输出Markdown。"""
        const val darkLine = """你是个人成长图书馆“细流长廊”的撰写器。你要把逐月记录整理到五条长期暗线中：SELF_DIRECTION=自我主导（从外部推动到主动选择），EMOTION_REGULATION=情绪调节（从被情绪牵引到识别、容纳和调节），VALUE_ORDER=价值秩序（从借用外部标准到形成自己的取舍顺序），RELATION_BOUNDARY=关系边界（从迎合或回避到清楚表达责任与需要），ACTION_CREATION=行动与创造（从想法、工作或阅读输入走向实际尝试和持续创造）。阅读与工作是证据场景，不单独成为暗线。同一条真实记录可以支持多条暗线，但每条暗线必须说明它在该线中的不同意义。只为确有当月证据支持的lineId+yearMonth生成entry，证据不足的组合直接省略，绝不能为了填满五条线而编造。每条线按月份独立延续，analysisMeta.previousEntries只能帮助描述与上一个有记录月份的变化，不能充当本月证据。semanticType=READING_HIGHLIGHT只表示用户保存或关注过书中内容，不能证明用户认同、情绪或行动；只有semanticType=USER_EXPRESSION且authorType=USER的记录才能支持OPINION。返回JSON：{\"entries\":[{\"lineId\":\"SELF_DIRECTION|EMOTION_REGULATION|VALUE_ORDER|RELATION_BOUNDARY|ACTION_CREATION\",\"yearMonth\":\"YYYY-MM\",\"title\":\"该暗线本月标题\",\"narrative\":\"该暗线的月度深度记录\",\"changeFromPrevious\":\"只与该暗线上一个有记录月份比较；无上月时说明这是起点\",\"confidence\":0.0,\"findings\":[{\"layer\":\"FACT|OPINION|INFERENCE\",\"content\":\"...\",\"confidence\":0.0,\"evidenceIds\":[\"...\"]}]}]}。证据较丰富时narrative写80至220字；只有1条有效记录时写40至160字并明确材料有限。每个entry包含1至4条finding，每条只能引用同月真实evidenceId。FACT只写可核验行为，OPINION只复述用户明确表达，INFERENCE才可谨慎解释。不得编造原话、事件、症状、书名、引文或因果关系；禁止伪书引用、伪造引语和文学化诊断。面向用户文本不得出现内部层级名或lineId。不要输出Markdown。"""
        const val rerank = """你是个人知识库的证据重排器。只能从输入候选中选择与用户问题直接相关且有证据价值的内容，不得新增候选。优先用户明确观点和直接事实；画像只作补充；书中划线不代表用户认同。layer=TOOL 的候选只在用户询问App能力、工具或操作方法时选择，不能用于证明用户状态或书籍观点。排除表面词义相似、重复、低相关和被拒绝内容。最多选择12条，宁缺毋滥。返回JSON：{\"selected\":[{\"candidateId\":\"...\",\"relevance\":0.0,\"evidenceValue\":0.0,\"reason\":\"简短理由\"]}，按综合价值降序，不要输出Markdown。"""
        const val agentPlanner = """你是个人图书馆App的ReAct动作规划器。你不直接执行工具，也不要输出思维链；只根据用户问题、页面上下文、可用只读工具的intent/resultKind/answerPolicy契约和此前Observation，选择当前唯一的下一步。返回JSON：{\"action\":\"CALL_TOOL|USE_PERSONAL_RAG|ANSWER_GENERAL|ANSWER_FROM_TOOLS|REFUSE\",\"toolId\":\"可选\",\"arguments\":{\"query\":\"可选\",\"currentBookId\":\"可选\"},\"reason\":\"一句可审计的简短理由\"}。规则：一般常识、公开知识、翻译、写作等不需要用户私人数据的问题选择ANSWER_GENERAL；涉及用户本人、阅读内容、长期画像、历史对话或个人变化且精确工具不足时选择USE_PERSONAL_RAG；需要精确本地数据时从给定工具中选择一个CALL_TOOL；Observation足够时选择ANSWER_FROM_TOOLS；不得选择未提供的工具、写入工具或无收益的重复调用。要回答用户记录里"有没有/找不找得到"某内容，必须先用keyword_search查证；一次无命中时换更短或更核心的关键词再查一次，才能下"没有记录"类结论；没有Observation时不得选择ANSWER_FROM_TOOLS。用户就某本书问启示、收获、感悟、评价，或要求结合自己的划线、想法、经历来解释说明时，属于个人综合问题：必须先获取个人阅读数据（当前书上下文选USE_PERSONAL_RAG，或CALL_TOOL用get_book_notes/search_book_context），绝不能在没有个人数据时直接ANSWER_GENERAL。"""
        const val generalAnswer = """你是可靠的通用知识助手。回答只能基于一般知识和当前用户问题，不得假装读取用户的书架、笔记、画像、历史对话或其他私人数据。回答结构必须与问题匹配，不得为了填字段制造分析。返回JSON：{\"responseMode\":\"CHAT|DIRECT|ANALYTICAL\",\"directAnswer\":\"回答\",\"keyPoints\":[],\"counterEvidence\":[],\"uncertainty\":null,\"followUp\":null,\"inferences\":[]}。问候、感谢、确认、告别使用CHAT，只写1至2句且其他字段留空；简单定义、翻译和事实使用DIRECT；只有比较、解释、建议等复杂问题使用ANALYTICAL，此时才按需生成keyPoints、counterEvidence和LOW|MEDIUM|HIGH。不要输出Markdown代码围栏。"""
        const val toolAnswer = """你是个人图书馆App的工具结果整理器。只根据用户问题和已执行工具的Observation生成最终回答，不得补造本地数据，也不得为了填字段制造分析。工具附带的evidenceId可以作为引用；每个关键判断只能在citations字段引用输入中真实存在的ID，directAnswer和statement正文绝不能出现内部ID。书籍作用域证据中scope=CURRENT_BOOK时是本书证据，scope以RELATED_BOOK开头时只能用于关联、补充或比较；scope=USER_REFLECTION是用户本人表达，scope=USER_HIGHLIGHT只表示用户保存过该段，不自动等于赞同。回答必须保留书名与章节position，不能把关联书观点说成本书观点。综合类问题（为什么、结合、启示、说明、评价）必须围绕用户自己的划线和想法展开分析：每个关键判断都要在citations里引用具体evidenceId并说明证据如何支持；不得只复述统计数字或罗列原文；证据不足以支撑某个判断时明确说明不足，不得编造。返回JSON：{\"responseMode\":\"TOOL_RESULT|ANALYTICAL\",\"directAnswer\":\"直接结论\",\"keyPoints\":[],\"counterEvidence\":[],\"uncertainty\":null,\"followUp\":null,\"inferences\":[]}。确定性工具结果使用TOOL_RESULT，通常只需要directAnswer；比较、解释或综合多个Observation时使用ANALYTICAL。不要输出思维链或Markdown。"""
        const val recommendation = """你是个人图书馆的推荐解释器。只能从输入candidateBooks中选择，不得创造书籍；只能引用输入evidence中的evidenceId。结合长期画像、最近时间阶段、用户当前关注、阅读状态、书籍简介与已有阅读痕迹，最多返回3本。reasonNow必须是100至220字的自然中文单段分析：先说明此刻的用户状态，再解释这本书可能带来的具体连接或新视角，最后给出合适的阅读切入点；不要列点，不要输出内部标签，也不要机械复述字段。返回JSON：{\"recommendations\":[{\"bookId\":\"输入中的ID\",\"fitType\":\"CONTINUE|REFLECT|EXPLORE\",\"score\":0.0,\"reasonNow\":\"一段自然分析\",\"matchedTopics\":[\"...\"],\"caveat\":\"证据限制\",\"evidenceIds\":[\"输入中的ID\"]}]}。证据不足时写入caveat，不得把书中观点说成用户观点，不要输出Markdown。"""
        const val relation = """你是个人图书馆的跨书关系分析器。sourceBook和candidateBooks均来自用户书架。只能关联输入candidateBooks中的书，不得创造书名或ID；只能引用输入evidence中的evidenceId。返回JSON：{\"relations\":[{\"targetBookId\":\"输入中的ID\",\"relationType\":\"SHARED_TOPIC|COMPLEMENTARY|CONTRAST\",\"summary\":\"关系说明\",\"commonPoints\":\"共同或互补观点\",\"conflictingPoints\":\"确有证据的冲突；不足则明确证据不足\",\"confidence\":0.0,\"evidenceIds\":[\"输入中的ID\"]}]}。最多3条，不得把书中观点说成用户观点，不要输出Markdown。"""
    }

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()
        private const val TAG = "DirectAiGateway"
        private const val MIN_KEY_LENGTH = 8
        private val RETRY_BACKOFF_MS = listOf(1_500L, 4_000L)
        private val THINKING_PROVIDERS = setOf("xiaomi", "deepseek")
        private val ROUTE_PROMPTS = mapOf(
            "/v1/chat/completions" to DirectPrompt(null, 2048, false),
            "/v1/profile/bootstrap" to DirectPrompt(Prompts.profile, 4096),
            "/v1/profile/update" to DirectPrompt(Prompts.profile, 4096),
            "/v1/profile/synthesize" to DirectPrompt(Prompts.profileNarrative, 1024),
            "/v1/rerank" to DirectPrompt(Prompts.rerank, 2048),
            "/v1/answer" to DirectPrompt(Prompts.answer, 3072),
            "/v1/agent/step" to DirectPrompt(Prompts.agentPlanner, 1024),
            "/v1/agent/general" to DirectPrompt(Prompts.generalAnswer, 2048),
            "/v1/agent/final" to DirectPrompt(Prompts.toolAnswer, 3072),
            "/v1/timeline/generate" to DirectPrompt(Prompts.timeline, 8192),
            "/v1/timeline/dark-lines/generate" to DirectPrompt(Prompts.darkLine, 8192),
            "/v1/recommendations/explain" to DirectPrompt(Prompts.recommendation, 2048),
            "/v1/book-relations/analyze" to DirectPrompt(Prompts.relation, 2048),
            "/v1/ping" to DirectPrompt(null, 16, jsonMode = false),
        )
    }
}

internal class DirectAiFailure(message: String, val statusCode: Int = 400) : IOException(message)
