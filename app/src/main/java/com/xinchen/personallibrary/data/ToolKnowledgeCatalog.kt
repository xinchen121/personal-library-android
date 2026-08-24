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
输出：直接结论、关键判断、反例或不同可能性、不确定性以及逐项引用。
副作用：回答成功后会保存本轮对话和引用，并触发画像、时间轴和向量索引的后台更新。
限制：只能引用输入中真实存在的证据 ID；证据不足时应明确不确定。""",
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
            description = """用途：依据带日期的用户想法、对话和长期画像识别阶段性变化。
触发条件：首次需要时间轴、用户手动刷新或新增个人证据后。
输入：个人证据、画像和近期对话。
输出：按时间排列的阶段、主题、判断和证据关联。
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
