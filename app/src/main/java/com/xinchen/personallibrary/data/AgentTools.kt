package com.xinchen.personallibrary.data

import com.xinchen.personallibrary.data.local.EvidenceChunkEntity
import com.xinchen.personallibrary.data.local.LibraryDao
import java.time.Instant
import java.time.ZoneId

enum class ToolRisk { READ_ONLY, WRITE, DESTRUCTIVE }

data class ToolDefinition(
    val id: String,
    val name: String,
    val description: String,
    val risk: ToolRisk = ToolRisk.READ_ONLY,
)

data class ToolCall(
    val toolId: String,
    val arguments: Map<String, String> = emptyMap(),
)

data class ToolEvidence(
    val ownerId: String,
    val bookTitle: String,
    val chapterTitle: String,
    val content: String,
    val bookId: String = "",
    val scope: String = "",
)

data class ToolExecutionResult(
    val toolId: String,
    val content: String,
    val changedState: Boolean = false,
    val answerReady: Boolean = true,
    val evidence: List<ToolEvidence> = emptyList(),
)

data class AgentPlan(
    val calls: List<ToolCall>,
    val useModelAfterTools: Boolean,
    val reason: String,
)

/**
 * Fast local planner. High-confidence deterministic requests are intercepted here;
 * ambiguous synthesis questions deliberately fall through to the existing RAG/model path.
 */
object AgentPlanner {
    private val countCues = listOf("多少", "几本", "几条", "数量", "统计", "总共", "合计", "最多", "最少")
    private val libraryCues = listOf("书", "笔记", "划线", "想法", "书评", "书架")
    private val contentSearchCues = listOf("提到", "谈到", "写到", "出现", "包含", "关于", "涉及")

    fun plan(input: String): AgentPlan? {
        val query = input.trim()
        if (query.isBlank()) return null
        if (query.contains("同步") && query.contains("微信读书")) return plan("sync_weread", query, "明确要求同步微信读书数据")
        if (listOf("更新画像", "生成画像", "刷新画像", "重新生成画像").any(query::contains)) return plan("update_long_term_profile", query, "明确要求更新长期画像")
        if (listOf("生成时间轴", "更新时间轴", "刷新时间轴", "重新生成时间轴").any(query::contains)) return plan("generate_timeline", query, "明确要求重新生成思想时间轴")
        if (listOf("重建向量", "更新向量", "重建检索", "更新检索数据").any(query::contains)) return plan("rebuild_embeddings", query, "明确要求重建本地向量")
        if (query.contains("切换") && listOf("小米", "MiMo", "DeepSeek", "GLM", "GPT", "Claude").any(query::contains)) return plan("switch_ai_model", query, "明确要求切换 AI 模型")
        val hasCurrentBookCue = query.contains("这本书") || query.startsWith("本书") || Regex("[，。！？、\\s]本书").containsMatchIn(query)
        if (hasCurrentBookCue) {
            if (countCues.any(query::contains) && listOf("笔记", "划线", "想法", "书评", "进度").any(query::contains)) return plan("get_book_stats", query, "当前书籍的精确统计问题")
            if (listOf("笔记", "划线", "想法", "书评").any(query::contains) && listOf("哪些", "查看", "列出", "原文").any(query::contains)) return plan("get_book_notes", query, "读取当前书籍的原始笔记")
            if (listOf("和《", "与《", "比较", "对比", "冲突").any(query::contains)) return plan("compare_books", query, "比较当前书籍与指定书籍")
            if (listOf("关联书", "关联哪些", "相关书").any(query::contains)) return plan("get_book_relations", query, "读取当前书籍的固定关联")
        }
        if (countCues.any(query::contains) && contentSearchCues.any(query::contains)) {
            return plan("count_keyword_occurrences", extractKeyword(query), "明确统计关键词在本地内容中的出现次数")
        }
        if (contentSearchCues.any(query::contains) && listOf("哪些书", "哪本书", "什么书").any(query::contains)) {
            return plan("keyword_search", extractKeyword(query), "明确查找包含某个关键词的书籍内容")
        }
        if (query.contains('《') && query.contains('》') && countCues.any(query::contains) && listOf("笔记", "划线", "想法", "书评", "进度").any(query::contains)) {
            return plan("get_book_stats", query, "明确指定书籍的精确统计问题")
        }
        if (countCues.any(query::contains) && libraryCues.any(query::contains)) {
            return plan("get_library_stats", query, "明确的本地图书馆统计问题")
        }
        if (listOf("哪些书", "列出书", "书单", "我的书架", "有什么书", "正在读什么").any(query::contains)) {
            return plan("list_books", query, "明确要求列出本地书籍")
        }
        if (query.contains('《') && query.contains('》') && listOf("笔记", "划线", "想法", "书评").any(query::contains)) {
            return plan("get_book_notes", query, "明确指定书籍并读取笔记")
        }
        if (listOf("长期画像", "我的画像", "你了解我", "你怎么看我", "你认为我是").any(query::contains)) {
            return plan("get_long_term_profile", query, "明确读取长期画像")
        }
        if (listOf("上次聊", "之前聊", "历史对话", "问过什么", "对话记录", "对话摘要").any(query::contains)) {
            return plan("search_conversations", query, "明确查找历史对话")
        }
        if (listOf("思想时间轴", "我的时间轴", "有哪些阶段", "最近的阶段").any(query::contains)) {
            return plan("get_timeline", query, "明确读取已有时间轴")
        }
        if (listOf("找出", "查找", "搜索", "找到", "提到").any(query::contains)) {
            return plan("keyword_search", extractKeyword(query), "明确要求在本地内容中查找")
        }
        ToolRegistry.match(query)?.let { return plan(it.toolId, query, it.reason) }
        return null
    }

    private fun plan(toolId: String, query: String, reason: String) = AgentPlan(
        calls = listOf(ToolCall(toolId, mapOf("query" to query))),
        useModelAfterTools = false,
        reason = reason,
    )

    internal fun extractKeyword(query: String): String {
        Regex("[“\"《]([^”\"》]{2,})[”\"》]").find(query)?.groupValues?.getOrNull(1)?.let { return it }
        return query.replace(Regex("(请|帮我|在|本地|知识库|笔记|里|中|找出|查找|搜索|找到|所有|哪些书|哪本书|什么书|提到|谈到|写到|出现|包含|关于|涉及|多少次|几次|次数|的|内容|原文)"), " ")
            .replace(Regex("[，。！？?、\\s]+"), " ").trim().split(' ').maxByOrNull(String::length).orEmpty().ifBlank { query }
    }
}

class LocalToolExecutor(
    private val dao: LibraryDao,
    private val scopedBookSearch: suspend (ToolCall) -> ToolExecutionResult = {
        ToolExecutionResult("search_book_context", "请先从书籍详情页进入 AI，再围绕当前书籍提问。")
    },
) {
    private val recommendationRepository = RecommendationRepository(dao)
    private val relationRepository = BookRelationRepository(dao)

    suspend fun execute(call: ToolCall): ToolExecutionResult = executeRecommendationTool(call) ?: when (call.toolId) {
        "list_capabilities" -> ToolExecutionResult(call.toolId, ToolRegistry.definitions.joinToString("\n") { "• ${it.name}：${it.description}" })
        "get_library_stats" -> libraryStats(call)
        "list_books" -> listBooks(call)
        "get_book_stats" -> bookStats(call)
        "get_book_notes" -> bookNotes(call)
        "search_book_context" -> scopedBookSearch(call)
        "keyword_search" -> keywordSearch(call)
        "count_keyword_occurrences" -> countKeywordOccurrences(call)
        "get_long_term_profile" -> longTermProfile(call)
        "search_conversations" -> conversations(call)
        "get_timeline" -> timeline(call)
        else -> ToolExecutionResult(call.toolId, "当前版本还不能执行这个工具。", answerReady = true)
    }

    private suspend fun executeRecommendationTool(call: ToolCall): ToolExecutionResult? = when (call.toolId) {
        "recommend_books", "explain_recommendation" -> recommendBooks(call)
        "get_book_relations" -> bookRelations(call)
        "compare_books" -> compareBooks(call)
        else -> null
    }

    private suspend fun recommendBooks(call: ToolCall): ToolExecutionResult {
        val recommendations = recommendationRepository.refreshHome(force = true)
        if (recommendations.isEmpty()) return ToolExecutionResult(call.toolId, "当前书架还没有足够数据形成推荐。")
        val evidence = recommendations.flatMap { item ->
            dao.getRecommendationEvidence("RECOMMENDATION", item.id).mapNotNull { link -> link.evidenceId.toLongOrNull()?.let { dao.getEvidenceChunk(it) } }
        }.distinctBy(EvidenceChunkEntity::id).take(12)
        val content = buildString {
            append("结合你当前的阅读进度、近期关注和已有阅读痕迹，推荐：\n\n")
            recommendations.forEachIndexed { index, item ->
                append("${index + 1}. 《${item.book.title}》：${item.reasonNow}")
                if (item.caveat.isNotBlank()) append("（限制：${item.caveat}）")
                append('\n')
            }
        }.trim()
        return ToolExecutionResult(call.toolId, content, evidence = evidence.map(::toolEvidence))
    }

    private suspend fun bookRelations(call: ToolCall): ToolExecutionResult {
        val book = resolveBook(call) ?: return ToolExecutionResult(call.toolId, "请指定书名，或从书籍详情页进入 AI 后再询问“这本书”。")
        val relations = relationRepository.refresh(book.id)
        if (relations.isEmpty()) return ToolExecutionResult(call.toolId, "《${book.title}》目前没有可展示的关联书籍，至少需要两本书。")
        val evidence = (dao.getEvidenceForBook(book.id, 4) + relations.flatMap { dao.getEvidenceForBook(it.book.id, 2) }).distinctBy(EvidenceChunkEntity::id).take(12)
        val content = buildString {
            append("《${book.title}》目前有 ${relations.size} 本关联书：\n\n")
            relations.forEachIndexed { index, item ->
                append("${index + 1}. 《${item.book.title}》· ${if (item.relationType == "SHARED_TOPIC") "共同主题" else "互补阅读"}\n")
                append(item.summary).append("\n关联观点：").append(item.commonPoints)
                append("\n不同可能性：").append(item.conflictingPoints).append("\n\n")
            }
        }.trim()
        return ToolExecutionResult(call.toolId, content, evidence = evidence.map(::toolEvidence))
    }

    private suspend fun compareBooks(call: ToolCall): ToolExecutionResult {
        val query = call.arguments["query"].orEmpty()
        val allBooks = dao.getAllBooks()
        val quoted = Regex("《([^》]+)》").findAll(query).map { it.groupValues[1] }.toList()
        val selected = quoted.mapNotNull { title -> allBooks.firstOrNull { it.title.contains(title) || title.contains(it.title) } }.toMutableList()
        allBooks.filter { query.contains(it.title, ignoreCase = true) }.sortedByDescending { it.title.length }.forEach { match -> if (selected.none { it.id == match.id }) selected += match }
        call.arguments["currentBookId"]?.let { id -> allBooks.firstOrNull { it.id == id }?.let { if (selected.none { selectedBook -> selectedBook.id == id }) selected.add(0, it) } }
        if (selected.size < 2) {
            call.arguments["currentBookId"]?.let { currentId ->
                dao.getBookRelations(currentId).firstOrNull()?.targetBookId?.let { relatedId ->
                    allBooks.firstOrNull { it.id == relatedId }?.let { related -> if (selected.none { it.id == related.id }) selected += related }
                }
            }
        }
        if (selected.size < 2) return ToolExecutionResult(call.toolId, "请指定两本书；如果说“这本书”，请先从书籍详情页进入 AI。")
        val first = selected[0]
        val second = selected.first { it.id != first.id }
        val firstEvidence = dao.getEvidenceForBook(first.id, 8)
        val secondEvidence = dao.getEvidenceForBook(second.id, 8)
        val sentEvidence = (firstEvidence.take(4) + secondEvidence.take(4)).distinctBy(EvidenceChunkEntity::id)
        val relation = BookRelationEngine.relate(BookRelationInput(first, firstEvidence), listOf(BookRelationInput(first, firstEvidence), BookRelationInput(second, secondEvidence)), 1).firstOrNull()
        val content = if (relation == null) "暂时没有足够证据比较《${first.title}》和《${second.title}》。" else buildString {
            append("《${first.title}》与《${second.title}》的本地证据比较：\n\n")
            append(relation.summary).append("\n关联观点：").append(relation.commonPoints)
            append("\n不同可能性：").append(relation.conflictingPoints)
            if (sentEvidence.isNotEmpty()) {
                append("\n\n证据位置：\n")
                sentEvidence.forEach { item ->
                    append("• 《${item.bookTitle}》")
                    if (item.chapterTitle.isNotBlank()) append(" · ${item.chapterTitle}")
                    append('\n')
                }
            }
        }
        return ToolExecutionResult(call.toolId, content, evidence = sentEvidence.map(::toolEvidence))
    }

    private suspend fun libraryStats(call: ToolCall): ToolExecutionResult {
        val stats = dao.getLibraryStats()
        val books = dao.getAllBooks()
        val query = call.arguments["query"].orEmpty()
        val ranking = if (query.contains("最多") || query.contains("最少")) {
            val sorted = if (query.contains("最少")) books.sortedBy { it.highlightCount + it.reflectionCount } else books.sortedByDescending { it.highlightCount + it.reflectionCount }
            sorted.filter { it.highlightCount + it.reflectionCount > 0 }.take(5)
        } else emptyList()
        val answer = buildString {
            append("你的本地图书馆共有 ${stats.bookCount} 本书，其中 ${stats.booksWithNotes} 本包含笔记。")
            append("目前保存了 ${stats.highlightCount} 条划线、${stats.reflectionCount} 条书籍想法，以及 ${stats.thoughtCount} 条个人记录。")
            if (ranking.isNotEmpty()) {
                append("\n\n按笔记数量排序：\n")
                ranking.forEachIndexed { index, book -> append("${index + 1}. 《${book.title}》：${book.highlightCount + book.reflectionCount} 条（划线 ${book.highlightCount}，想法 ${book.reflectionCount}）\n") }
            }
        }.trim()
        return ToolExecutionResult(call.toolId, answer)
    }

    private suspend fun listBooks(call: ToolCall): ToolExecutionResult {
        val books = dao.getAllBooks().sortedByDescending { it.updatedAt }
        if (books.isEmpty()) return ToolExecutionResult(call.toolId, "你的本地图书馆目前还没有书籍。")
        val content = buildString {
            append("你的书架目前有 ${books.size} 本书：\n")
            books.take(30).forEachIndexed { index, book ->
                append("${index + 1}. 《${book.title}》")
                if (book.author.isNotBlank()) append(" · ${book.author}")
                append(" · 进度 ${(book.readingProgress * 100).toInt()}% · ${book.highlightCount + book.reflectionCount} 条笔记\n")
            }
            if (books.size > 30) append("其余 ${books.size - 30} 本可在书架页面查看。")
        }.trim()
        return ToolExecutionResult(call.toolId, content)
    }

    private suspend fun bookStats(call: ToolCall): ToolExecutionResult {
        val book = resolveBook(call) ?: return ToolExecutionResult(call.toolId, "没有在本地书架中识别到你指定的书名。")
        return ToolExecutionResult(call.toolId, "《${book.title}》当前阅读进度为 ${(book.readingProgress * 100).toInt()}%，共有 ${book.highlightCount} 条划线和 ${book.reflectionCount} 条想法。")
    }

    private suspend fun bookNotes(call: ToolCall): ToolExecutionResult {
        val query = call.arguments["query"].orEmpty()
        val book = resolveBook(call) ?: return ToolExecutionResult(call.toolId, "没有在本地书架中识别到你指定的书名。")
        val highlights = dao.getHighlights(book.id)
        val reflections = dao.getReflections(book.id)
        val includeHighlights = !query.contains("想法") && !query.contains("书评") || query.contains("笔记")
        val includeReflections = !query.contains("划线") || query.contains("笔记")
        val evidence = mutableListOf<EvidenceChunkEntity>()
        if (includeHighlights) highlights.take(12).forEach { evidence += dao.getEvidenceBySourcePrefix("highlight", "${it.id}:") }
        if (includeReflections) reflections.take(12).forEach { evidence += dao.getEvidenceBySourcePrefix("reflection", "${it.id}:") }
        val selected = evidence.distinctBy(EvidenceChunkEntity::id).take(16)
        val content = buildString {
            append("《${book.title}》共有 ${highlights.size} 条划线和 ${reflections.size} 条想法。")
            if (selected.isEmpty()) append("\n当前没有可展示的笔记原文。") else {
                append("\n\n以下是本地原始记录：\n")
                selected.forEachIndexed { index, item ->
                    append("${index + 1}. ")
                    if (item.chapterTitle.isNotBlank()) append("${item.chapterTitle}：")
                    append(item.content).append('\n')
                }
            }
        }.trim()
        return ToolExecutionResult(call.toolId, content, evidence = selected.map(::toolEvidence))
    }

    private suspend fun keywordSearch(call: ToolCall): ToolExecutionResult {
        val keyword = call.arguments["query"].orEmpty().trim()
        if (keyword.isBlank()) return ToolExecutionResult(call.toolId, "请告诉我要查找的关键词。")
        val hits = dao.searchEvidenceByKeyword(keyword, 16).filter { it.sourceType != "tool_doc" }
        if (hits.isEmpty()) return ToolExecutionResult(call.toolId, "没有在本地知识库中找到包含“$keyword”的内容。")
        val content = buildString {
            append("在本地知识库中找到 ${hits.size} 条与“$keyword”直接匹配的内容：\n\n")
            hits.forEachIndexed { index, item ->
                append("${index + 1}. ")
                val source = listOf(item.bookTitle, item.chapterTitle).filter(String::isNotBlank).joinToString(" · ")
                if (source.isNotBlank()) append("$source：")
                append(item.content).append('\n')
            }
        }.trim()
        return ToolExecutionResult(call.toolId, content, evidence = hits.map(::toolEvidence))
    }

    private suspend fun countKeywordOccurrences(call: ToolCall): ToolExecutionResult {
        val keyword = call.arguments["query"].orEmpty().trim()
        if (keyword.isBlank()) return ToolExecutionResult(call.toolId, "请告诉我要统计的关键词。")
        val contents = buildList {
            addAll(dao.getAllHighlights().map { it.text })
            addAll(dao.getAllReflections().map { it.content })
            addAll(dao.getAllThoughts().map { it.content })
        }
        val matchedRecords = contents.filter { it.contains(keyword, ignoreCase = true) }
        val occurrences = matchedRecords.sumOf { content -> countOccurrences(content, keyword) }
        val hits = dao.searchEvidenceByKeyword(keyword, 12).filter { it.sourceType != "tool_doc" }.distinctBy { it.sourceType to it.sourceId.substringBeforeLast(':') }
        return ToolExecutionResult(
            call.toolId,
            if (occurrences == 0) "关键词“$keyword”没有出现在当前本地笔记中。" else "关键词“$keyword”在当前本地笔记中共出现 $occurrences 次，分布在 ${matchedRecords.size} 条原始记录里。",
            evidence = hits.map(::toolEvidence),
        )
    }

    private suspend fun longTermProfile(call: ToolCall): ToolExecutionResult {
        val claims = dao.getActiveProfileClaims()
        val narrative = claims.firstOrNull { it.layer == "NARRATIVE" }
        if (narrative == null) return ToolExecutionResult(call.toolId, "长期画像还没有形成。你可以先同步数据或结束一次完整对话，再更新画像。")
        val supporting = claims.filter { it.layer != "NARRATIVE" }.take(8)
        val content = buildString {
            append(narrative.statement)
            if (supporting.isNotEmpty()) {
                append("\n\n主要形成依据：\n")
                supporting.forEach { append("• ${it.statement}\n") }
            }
        }.trim()
        return ToolExecutionResult(call.toolId, content)
    }

    private suspend fun conversations(call: ToolCall): ToolExecutionResult {
        val summaries = dao.getRecentConversationSummaries(8)
        if (summaries.isEmpty()) return ToolExecutionResult(call.toolId, "目前还没有已经沉淀的历史对话摘要。")
        return ToolExecutionResult(call.toolId, buildString {
            append("最近保存的对话摘要：\n\n")
            summaries.forEachIndexed { index, item -> append("${index + 1}. ${item.title}：${item.summary}\n") }
        }.trim())
    }

    private suspend fun timeline(call: ToolCall): ToolExecutionResult {
        val periods = dao.getRecentTimelinePeriods(8).reversed()
        if (periods.isEmpty()) return ToolExecutionResult(call.toolId, "思想时间轴目前还没有可读取的阶段。")
        return ToolExecutionResult(call.toolId, buildString {
            append("当前思想时间轴包含 ${periods.size} 个近期阶段：\n\n")
            periods.forEachIndexed { index, item ->
                append("${index + 1}. ${date(item.startAt)}—${date(item.endAt)} · ${item.title}\n${item.summary}\n")
            }
        }.trim())
    }

    private suspend fun findBook(query: String) = dao.getAllBooks().let { books ->
        val quoted = Regex("《([^》]+)》").find(query)?.groupValues?.getOrNull(1)
        books.firstOrNull { quoted != null && (it.title.contains(quoted) || quoted.contains(it.title)) }
            ?: books.filter { query.contains(it.title) }.maxByOrNull { it.title.length }
    }

    private suspend fun resolveBook(call: ToolCall) = call.arguments["currentBookId"]?.let { currentId -> dao.getAllBooks().firstOrNull { it.id == currentId } }
        ?: findBook(call.arguments["query"].orEmpty())

    private fun toolEvidence(item: EvidenceChunkEntity) = ToolEvidence(item.id.toString(), item.bookTitle, item.chapterTitle, item.content, item.bookId.orEmpty())
    private fun countOccurrences(content: String, keyword: String): Int {
        if (keyword.isBlank()) return 0
        var count = 0
        var start = 0
        while (true) {
            val index = content.indexOf(keyword, start, ignoreCase = true)
            if (index < 0) return count
            count++
            start = index + keyword.length
        }
    }
    private fun date(raw: Long): String = Instant.ofEpochSecond(if (raw > 10_000_000_000L) raw / 1000 else raw).atZone(ZoneId.systemDefault()).toLocalDate().toString()
}
