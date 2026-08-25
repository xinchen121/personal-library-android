package com.xinchen.personallibrary.data

data class ToolKnowledge(
    val id: String,
    val name: String,
    val description: String,
)

/**
 * Searchable descriptions of capabilities that actually exist in the app.
 * Add or update the matching knowledge-base/tools/TOOL_CATALOG.md entry whenever a tool changes.
 */
object ToolKnowledgeCatalog {
    val entries = listOf(
        ToolKnowledge(
            id = "plan_next_agent_step",
            name = "动态 ReAct 规划",
            description = """用途：根据用户问题和此前工具 Observation，每次选择一个下一步动作，最多循环三步。
输出：调用一个只读工具、进入个人 RAG、进入通用模型、整理工具结果或安全拒绝。
副作用：无；只记录动作、工具名和简短可审计理由，不保存模型隐藏思维链。
限制：只允许 Android 已实现的只读工具白名单；写操作不能由模型自主触发。""",
        ),
        ToolKnowledge(
            id = "answer_general",
            name = "通用模型回答",
            description = """用途：回答不依赖用户私人数据的一般知识、公开知识、翻译或写作问题。
触发条件：明显通用问题由本地 GENERAL_MODEL 路由直接进入；模糊问题由动态 Planner 判断。
输入：仅用户问题。
副作用：保存本轮对话，不读取或发送书架、笔记、画像、历史对话和本地语义检索结果。""",
        ),
        ToolKnowledge(
            id = "get_library_stats",
            name = "精确统计图书馆",
            description = """用途：直接从本地数据库统计书籍、包含笔记的书籍、划线、书籍想法和个人记录数量。
触发条件：问题包含多少、几本、几条、总共、最多、最少等统计意图。
输出：精确数量；询问最多或最少时同时返回按书籍分组的排名。
副作用：无，只读。
限制：统计的是已同步或已导入手机本地数据库的数据，不根据语义检索片段推测。""",
        ),
        ToolKnowledge(
            id = "list_books",
            name = "列出本地书架",
            description = """用途：列出本地书架中的书名、作者、阅读进度和笔记数量。
触发条件：用户询问有哪些书、书单、书架或正在阅读什么。
输出：最多三十本最近更新的书籍摘要。
副作用：无，只读。""",
        ),
        ToolKnowledge(
            id = "get_book_stats",
            name = "精确统计单本书",
            description = """用途：读取明确书籍或当前详情页书籍的阅读进度、划线数和想法数。
触发条件：问题同时具有单书上下文和多少、几条、进度等统计意图。
输出：该书的本地精确统计。
副作用：无，只读。""",
        ),
        ToolKnowledge(
            id = "get_book_notes",
            name = "读取指定书籍笔记",
            description = """用途：按照明确书名读取划线和用户想法，并关联可点击的本地原始证据。
触发条件：问题同时给出《书名》和笔记、划线、想法或书评。
输出：精确数量与最多十六个原始片段。
副作用：无，只读。""",
        ),
        ToolKnowledge(
            id = "introduce_book",
            name = "个性化介绍书籍",
            description = """用途：先读取书籍简介、阅读状态和该书真实划线与想法，再由模型生成详细介绍。
触发条件：用户从书籍详情页或以《书名》询问介绍、故事情节、主要内容或讲了什么。
输出：故事或核心内容概览、用户可能感兴趣的部分，以及有证据支撑的克制积极反馈。
副作用：无，只读。
限制：划线只代表用户保存过，不自动等于赞同；没有真实阅读痕迹时不得编造个性化夸奖。""",
        ),
        ToolKnowledge(
            id = "search_book_context",
            name = "书籍作用域检索",
            description = """用途：限定在当前详情页书籍及已确认关联书中检索观点、章节和原文位置。
触发条件：用户围绕当前书询问含义、观点、冲突或关联位置。
输出：带书名、章节、scope 和原文的证据。
副作用：无，只读。
限制：关联书证据只能用于补充或比较，不能冒充当前书观点。""",
        ),
        ToolKnowledge(
            id = "keyword_search",
            name = "关键词精确检索",
            description = """用途：在原文、书名和章节中查找明确关键词。
触发条件：找出、查找、搜索、找到、提到等明确检索动作。
输出：直接包含关键词的本地原始片段和引用。
副作用：无，只读。
限制：同义表达应改用语义检索。""",
        ),
        ToolKnowledge(
            id = "count_keyword_occurrences",
            name = "统计关键词出现次数",
            description = """用途：在原始划线、书籍想法和个人记录中精确统计关键词出现次数。
触发条件：问题同时包含多少次、几次等数量意图和出现、提到、包含等内容检索意图。
输出：关键词总出现次数、命中的原始记录数量和最多十二条引用证据。
副作用：无，只读。
限制：基于原始记录统计，不对分块索引计数，避免重叠分块造成重复。""",
        ),
        ToolKnowledge(
            id = "get_long_term_profile",
            name = "读取长期画像",
            description = """用途：读取综合长期画像和主要形成依据。
触发条件：用户明确询问长期画像或系统如何认识自己。
输出：一段综合画像描述及最多八条依据。
副作用：无，只读。""",
        ),
        ToolKnowledge(
            id = "search_conversations",
            name = "读取历史对话摘要",
            description = """用途：读取已经结束并沉淀的历史对话摘要。
触发条件：用户询问上次聊过什么、以前问过什么或历史对话。
输出：最近八次对话的标题与摘要。
副作用：无，只读。""",
        ),
        ToolKnowledge(
            id = "get_timeline",
            name = "读取思想时间轴",
            description = """用途：读取本地已经生成的月度小传，不触发重新分析。
触发条件：用户询问自己的时间轴、月度小传或近期变化。
输出：月份、标题与月度叙事。
副作用：无，只读。""",
        ),
        ToolKnowledge(
            id = "recommend_books",
            name = "读取当前推荐",
            description = """用途：读取首页当前已经生成的最多三本个性化推荐及其依据。
触发条件：用户询问推荐几本书、适合读什么或现在看什么书。
输出：与首页同一批推荐，不因提问而换批次。
副作用：无，只读。
限制：推荐动作优先于“几本”等数量词；画像或时间轴未就绪时不生成推荐。""",
        ),
        ToolKnowledge(
            id = "refresh_recommendations",
            name = "更换推荐批次",
            description = """用途：生成并保存一批新的首页推荐。
触发条件：用户明确说换一批、换一组、重新推荐或刷新推荐。
输出：新的最多三本推荐。
副作用：替换首页当前推荐批次；属于写操作，模型不能自主调用。""",
        ),
        ToolKnowledge(
            id = "explain_recommendation",
            name = "解释当前推荐",
            description = """用途：读取当前首页推荐及其真实证据，再由模型说明为什么此刻推荐。
触发条件：用户明确询问为什么推荐。
输出：自然语言解释与可点击证据。
副作用：无，只读。""",
        ),
        ToolKnowledge(
            id = "get_book_relations",
            name = "读取关联书籍",
            description = """用途：读取当前或指定书籍已经保存的关联书、共同点、互补点和证据限制。
触发条件：用户询问这本书关联哪些书或相关书。
输出：固定可浏览的关联关系与本地依据。
副作用：无，只读。""",
        ),
        ToolKnowledge(
            id = "compare_books",
            name = "比较两本书",
            description = """用途：比较两本明确书籍，或当前书与另一书的共同点、互补点和冲突。
触发条件：问题包含比较、对比、冲突以及两个可解析书籍对象。
输出：基于两书各自证据的模型整理结果。
副作用：无，只读。""",
        ),
        ToolKnowledge(
            id = "list_capabilities",
            name = "列出系统能力",
            description = """用途：说明当前 App 已注册并可执行的工具。
触发条件：用户询问你会什么、有哪些工具或功能。
输出：工具名称与用途。
副作用：无，只读。""",
        ),
        ToolKnowledge(
            id = "search_local_knowledge",
            name = "检索本地知识库",
            description = """用途：从本机知识库查找与问题相关的书籍划线、用户想法、历史对话、长期画像和工具说明。
触发条件：用户的问题依赖个人资料、读书内容、过往想法，或者询问 App 具备什么能力时。
检索方式：先做关键词直接匹配，同时计算本地语义向量相似度，再合并、去重和限制来源数量。
输入：自然语言查询。
输出：带来源类型、书名、章节、内容和相关度的候选片段。
副作用：无，只读。
限制：当前本地 PDF 导入只登记文件，尚未自动解析 PDF 正文；微信读书划线、想法和已建立索引的数据可以检索。""",
        ),
        ToolKnowledge(
            id = "rerank_evidence",
            name = "重排检索证据",
            description = """用途：对本地召回的候选证据进行二次排序，删除表面相似、重复或价值较低的结果。
触发条件：本地检索得到多个候选，需要发送给回答模型之前。
输入：用户问题和候选证据。
输出：最多十二条经过筛选的证据。
副作用：无，只读。
限制：需要连接已配置模型的 AI Worker；失败时使用本地规则排序。""",
        ),
        ToolKnowledge(
            id = "answer_with_citations",
            name = "生成带引用的回答",
            description = """用途：根据原始证据、相关长期画像和近期对话生成结构化回答。
触发条件：完成检索和证据重排后。
输入：问题、证据、画像和近期对话。
输出：固定 JSON 外壳，并通过 CHAT、DIRECT、GROUNDED、ANALYTICAL、TOOL_RESULT 或 REFUSAL 模式按问题复杂度选择实际栏目；不需要的字段为空。
副作用：回答成功后会保存本轮对话和引用；个性化检索或工具产生新个人证据时，会触发画像、时间轴和向量索引的后台更新。
限制：只能引用输入中真实存在的证据 ID；禁止为了填充结构制造关键判断、反例或引用。""",
        ),
        ToolKnowledge(
            id = "update_long_term_profile",
            name = "更新长期画像",
            description = """用途：从用户明确表达的事实和观点中提取稳定、可复用的长期画像。
触发条件：首次建立画像、同步新数据或完成新对话后。
输入：尚未处理或内容发生变化的证据，以及已有画像。
输出：带置信度和原始证据关联的画像结论。
副作用：写入或删除本地画像记录。
限制：书籍原文、工具说明和 AI 推测不能直接当成用户观点；画像仍需要增加用户查看与纠正界面。""",
        ),
        ToolKnowledge(
            id = "generate_timeline",
            name = "生成思想时间轴",
            description = """用途：依据带日期的用户想法、对话和阅读记录生成逐月小传。
触发条件：首次需要时间轴、用户手动刷新或新增个人证据后。
输入：个人证据、画像和近期对话。
输出：按月份排列的标题、主题、小传、判断和证据关联。
副作用：替换本地保存的时间轴分析结果。
限制：不是医学或心理诊断；书籍原文和工具说明不作为个人状态证据。""",
        ),
        ToolKnowledge(
            id = "resolve_citation",
            name = "打开引用证据",
            description = """用途：从回答中的引用卡片回到本地原始内容。
触发条件：用户点击回答下方的证据卡片。
输入：引用 ID。
输出：来源类型、书名、章节、日期和完整内容。
副作用：无，只读。
限制：只能打开仍存在于本地数据库中的来源。""",
        ),
        ToolKnowledge(
            id = "sync_weread",
            name = "同步微信读书",
            description = """用途：同步微信读书书架、划线和用户书评或想法。
触发条件：用户配置微信读书 API Key 后主动同步。
输入：保存在本机安全存储中的微信读书 API Key。
输出：书籍、划线和想法，并重建本地索引。
副作用：更新本地数据库并可能触发画像、时间轴和向量更新。
限制：依赖微信读书接口和网络连接；API Key 不写入知识库。""",
        ),
        ToolKnowledge(
            id = "switch_ai_model",
            name = "选择 AI 模型",
            description = """用途：在已配置 API Key 的模型供应商之间切换回答、重排、画像和时间轴使用的模型。
触发条件：用户在设置中选择模型。
输入：模型供应商 ID。
输出：后续请求采用的新模型。
副作用：保存本机模型选择。
限制：默认是小米 MiMo；模型 URL 和具体模型名由 Worker 的模型注册表管理，未配置 API Key 的模型不可用。""",
        ),
    )
}
