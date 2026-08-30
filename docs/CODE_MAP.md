# 代码结构拆解图

最后核对：2026-08-30。本文回答三个问题：从入口开始调用如何流动、每个模块干什么、
每个函数有多少个/干什么。用途是模块拆解决策：拆谁、怎么拆、拆完谁受影响。
函数计数来自源码统计，改动后请同步本文。

## 0. 总览：从入口开始的一条线

```text
MainActivity（20 行，仅 setContent）
  └─ XinchenApp（ui/XinchenApp.kt，1217 行）        ← 全部页面 + 导航 + 底部栏
       └─ MainViewModel（ui/MainViewModel.kt，826 行） ← 唯一 ViewModel，把 UI 动作转成业务调用
            └─ PersonalLibraryAppGraph（infrastructure/，76 行） ← 手写组合根，创建所有依赖
                 ├─ Room：AppDatabase + LibraryDao（138 个函数，唯一存储）
                 ├─ AiGateway/DirectAiGateway             ← 直连 AI 供应商
                 ├─ WeReadGateway                          ← 微信读书 API
                 ├─ ApiKeyStore（Android Keystore 加密）
                 └─ data/ 领域模块 + feature/ 业务协调器
```

分层规则（ARCHITECTURE.md 已定）：UI 只能调 MainViewModel → feature 协调器 → data 领域模块 →
infrastructure 适配器。反向禁止。

## 1. 启动链（App 冷启动发生什么）

| 步骤 | 位置 | 做什么 |
|---|---|---|
| 1 | `MainActivity.setContent` | 挂载 XinchenApp |
| 2 | `MainViewModel.init` | 构建 `PersonalLibraryAppGraph`（一次性创建 DAO、网关、全部 Repository/Coordinator） |
| 3 | init 内 6 个 Flow 收集 | books/thoughts、划线想法、活动时间戳、embedding 计数、timeline periods/darkLines、推荐 → 全部转成 Compose State |
| 4 | init 内 `PersonalizationReadiness` | combine(时间轴非空, 叙事画像存在) → `personalizationReady`，决定个性化功能是否放行 |
| 5 | `restoreConversation()` | 恢复上次活动会话 |

## 2. AI 问答主链（semanticSearch 开始）

```text
ui 输入框 → MainViewModel.semanticSearch(query)
  → ChatCoordinator.prepare()                    判定六种路由（纯函数，可单测）
     ├─ PersonalizationRequired → 存用户消息+模板提示，结束
     ├─ Template               → GreetingTemplatePool 本地模板回答
     ├─ GeneralModel           → MainViewModel.executeGeneralModel
     ├─ DeterministicTool      → MainViewModel.executeToolPlan
     ├─ DynamicAgent           → MainViewModel.executeDynamicAgent
     └─ PersonalRag            → MainViewModel.executePersonalRag
  → ChatExecutionCoordinator（feature/chat，239 行）  有界三步执行
     ├─ generalAnswer()     通用问题：只发问题，不发个人数据
     ├─ personalRag()       本机检索 Top50 → RetrievalPolicy 24 候选 → rerank 12 → /v1/answer
     ├─ dynamicAgent()      /v1/agent/step 最多 3 步 + 只读工具 → /v1/agent/final
     └─ deterministicTools() AgentPlanner 关键词计划 → LocalToolExecutor 执行 → 校验
  → 工具执行：AgentTools.LocalToolExecutor（data/AgentTools.kt，25 个函数）
  → 检索执行：LocalEmbeddingRepository.semanticSearch + HybridSearchScoring + RetrievalPolicy
  → 模型调用：DirectAiGateway.invoke（13 条逻辑路由→提示词→OpenAI/Anthropic 协议）
  → 校验：AnswerIntegrityValidator（引用必须来自输入证据）
  → 落库：ChatHistoryRepository（写会话/引用/分段）→ Room
  → UI：ChatBubble + CitationCardView + RetrievalTraceScreen（工具与检索过程页）
```

## 3. 数据生成链（同步 → 检索资产）

```text
设置页「立即同步」→ MainViewModel.syncWeRead
  → LibraryCoordinator.syncWeRead → LibraryRepository.syncWeRead（4 个 sync*/parse* 函数）
     → WeReadGateway.call（HTTP）→ WeReadCatalogParser（3 个纯函数）→ books/highlights/reflections 落库
  → LocalAnalysisIndexer.rebuild()（8 个函数）：全部来源 → 160 字/重叠 40 证据块 → evidence_chunks
     + cognitive_records；工具说明经 ToolKnowledgeCatalog 以 tool_doc 来源入索引
  → LocalEmbeddingRepository.embedAll()：Gecko 本机模型向量化 → embedding_records（BLOB）
  → 完成后自动 generateTimeline（若有 Key）→ 见第 4 链
```

## 4. 时间轴/画像链

```text
MainViewModel.generateTimeline
  → TimelineCoordinator.generate（feature/timeline，21 行，纯转发）
  → ProfileRepository.updateProfile（画像 claims）+ synthesizeNarrative（叙事画像）
  → TimelineRepository.generate（606 行，28 个函数）
     ├─ generateMonthlyTimeline → 请求/解析/校验月度小传 → timeline_periods*
     ├─ generateDarkLines      → 五条暗线证据校验    → timeline_dark_line_*
     └─ TimelineEvidencePolicy（6 个纯函数）：OPINION 必须有用户表达证据，否则拒绝
  → 推荐：RecommendationRepository.rank/refreshHome → RecommendationExplanationRepository.enrich（解释文案）
  → UI：TimelineOverview + DarkLineGallery + ProfileScreen
```

## 5. 模块明细（类数/函数数/每个函数干什么）

### ui/XinchenApp.kt — 36 个 Composable，按页面分组

| 页面组 | Composable | 作用 |
|---|---|---|
| 框架 | XinchenApp、Page | NavHost + 底部导航 + 统一页头 |
| 首页 | HomeScreen（含“过去的你”召回卡）、PersonalizationRecommendationSection、RecommendationExpandableCard | 看板统计 + 此刻推荐卡（展开解释/反馈） |
| 档案 | HighlightArchiveScreen、ThoughtArchiveScreen | 划线/想法归档列表 |
| 书架 | LibraryScreen | 书列表 + 文件导入 |
| 阅读 | ReaderScreen、RecommendationExplanationCard | 书详情：划线、想法、关联书、问 AI 入口 |
| 记录 | RecordScreen | 手动写想法表单 |
| 时间轴 | TimelineScreen（总览大厅/成长脉络两分段；成长脉络=观点演变候选+确认节点+五条暗线合并视图）、ViewpointEvolutionScreen、ViewpointCandidateCard、ViewpointConfirmedCard、TimelineOverview、OverviewPeriodCard、DarkLineGallery、DarkLineEntryCard、TopicTimelineAnalysis、TimelineReason | 总览大厅（月度小传）+ 细流长廊（五条暗线），含纯函数 formatYearMonth/monthEvidenceLabel/darkLineEvidenceLabel/darkLineReasonNote/bookMentionPrefix/bookContextDraft |
| 对话 | ChatBubble、CitationCardView、CitationDetailScreen | 消息气泡 + 引用卡 + 引用详情 |
| 轨迹 | RetrievalTraceScreen、agentActionLabel、retrievalLayer、uncertaintyLabel | 工具与检索过程页（透明化） |
| 画像 | ProfileScreen、ProfileDetailScreen、profileStatus | 画像确认/拒绝/删除 |
| 设置 | DisplayNameSettingsCard（其余在 AiScreen 等） | 称呼、Key、同步、模型选择 |

### ui/MainViewModel.kt — 62 个函数，按职责分五组（拆分候选见第 6 节）

| 组 | 函数 | 作用 |
|---|---|---|
| 聊天入口（~14） | semanticSearch、executeGeneralModel、executePersonalRag、executeDynamicAgent、executeToolPlan、executeScopedBookSearch(Direct)、finishAgentAnswer、handlePersonalRagResult、applyChatProgress、persistLostUserMessage、chatExecutionRequest、executeAgentTool、updateRetrievalTrace、endConversation | 路由分发 + 五条执行路径 + 进度/轨迹映射 + 失败兜底 |
| 库与同步（~9） | importBook、selectBook、selectRecommendedBook、openBook、setAiBookContext、clearAiBookContext、saveThought、syncWeRead、connectAndTestWeRead/disconnectWeRead | 书架/阅读上下文/微信读书生命周期 |
| 画像·时间轴·推荐（~9） | refreshTimeline、generateTimeline、darkLineNotice、timelineMessage、refreshRecommendations、refreshAndExplainRecommendations、feedbackRecommendation、selectProfile、confirmProfile/rejectProfile/deleteProfile/updateProfileStatus | 三个数据生成/治理入口 |
| 设置与资产（~9） | selectAiModel、saveAiProviderKey、clearAiProviderKey、selectedModelId、aiServiceUrl、directAuthorization、saveDisplayName、generateEmbeddings、importEmbeddingModel/Tokenizer、importPrivateFile、rebuildAnalysisIndex、searchLocalAnalysis | 模型/Key/本地模型文件管理 |
| 纯映射与格式化（~10） | toUiTrace(×2)、toUiBook、consumeMessage、message、formatDate/DateTime/UnixDate、currentAgentBookContext、sections | State 转换工具 |

### feature/ — 业务协调器（薄层，每个流程一个入口）

| 文件 | 函数数 | 关键函数与作用 |
|---|---|---|
| chat/ChatCoordinator | 1 | `prepare`：确定性路由决策（纯函数，13 个单测） |
| chat/ChatExecutionCoordinator | 5 | `generalAnswer`/`personalRag`/`dynamicAgent`/`deterministicTools`：四条执行管线；`setupMessage`：回答前就绪检查 |
| chat/ChatHistoryRepository | 11 | `saveToolResponse`/`saveStructuredAgentResponse`/`saveGroundedRagResponse`/`saveLocalResponse`/`saveUserMessage`：按回答类型持久化会话+引用；`toolCitations` 等 4 个映射 + `structuredRecord` 组装 |
| chat/ChatToolFacade | 3 | `execute`/`find`：确定性工具的 UI 副作用（模型切换、时间轴提示） |
| library/LibraryCoordinator | 10 | `connectWeRead`/`syncWeRead`/`addThought`/`importBook`/`rebuildAnalysisIndex`/`rebuildEmbeddings` 等：同步+索引+向量重建编排 |
| timeline/TimelineCoordinator | 1 | `generate`：画像更新 → 时间轴+暗线（转发层） |
| recommendation/RecommendationCoordinator | 2 | `refreshAndExplain`/`recordFeedback`：推荐刷新+解释 enrich |

### data/ — 领域策略与数据能力

| 文件 | 函数数 | 作用与关键函数 |
|---|---|---|
| ChatRouter（47 行） | 4 | `decide` 六路路由；`afterRetrieval` 决定直答 vs RAG；`removeConversationEchoes` 防自引 |
| AgentTools（481 行） | 25 | `AgentPlanner.plan` 中文关键词→工具计划；`ToolResultValidator.validate` 结果契约；`LocalToolExecutor.execute` + 14 个具体工具（书架统计/关键词检索/次数统计/时间轴/画像/推荐/书关系…）；`resolveBook` 书名解析 |
| AgentRepository | 7 | `nextStep`（/v1/agent/step）、`generalAnswer`、`finalAnswer`：动态 ReAct 的三个模型调用 + 解析 |
| RetrievalPolicy | 5 | `candidates` Top50→24 候选裁剪；`fallbackSelection` 无向量兜底；`evidencePriority` 分层优先级 |
| HybridSearchScoring | 4 | `combine` 语义+关键词混合评分；`directScore` 纯关键词分 |
| LocalAnalysisIndexer | 8 | `rebuild` 全量重建证据索引；`split`/`findSentenceBoundary` 中文分块；来源→layer 映射 |
| LocalEmbeddingRepository | 5 | `embedAll` 批量向量化；`semanticSearch` 本机余弦检索（Top50） |
| EmbeddingRepository / VectorCodec / HybridSearchScoring | 4/3/4 | 向量 BLOB 编解码与评分纯函数 |
| LibraryRepository | 23 | 微信读书同步 4 函数（syncShelfAndCandidates/fetchNotebookItems/syncNotebookItem/parseHighlights）；会话写入 3 函数（saveConversationExchange/saveUserMessage/saveConversationMessage）；本地记录 3 函数（addBook/addThought/getHighlights/getReflections）；索引 3 函数 |
| ProfileRepository | 15 | `updateProfile` 画像 claims 增量；`synthesizeNarrative` 叙事画像；`rerank` 候选重排；`answer` /v1/answer 个人问答；`confirm/reject/delete/evidenceFor` 画像治理 |
| TimelineRepository | 28 | `generate` 总入口；月度小传 8 个 parse/build 函数；暗线 5 个 parse/校验函数；HTTP 3 个 postJson*；`TimelineEvidencePolicy` 之外的第二道校验（evidenceQuality/isUserExpression） |
| TimelineEvidencePolicy | 6 | 纯函数：证据质量门槛、用户表达判定（防把书摘写成用户观点） |
| ViewpointEvolutionRepository | 6 | `candidates` 确定性候选推导（相似度阈值 0.72）；`confirm`/`dismiss` 落库用户裁决；`snapshot` 组装候选+已裁决 |
| DailyRecallPolicy | 3 | `pick` 每日召回选择（同天稳定/隔天轮换/新语料回退最早）；纯函数 3 项单测 |
| TimelineNarratives | 7 | 小传/暗线的界面文案纯函数 |
| RecommendationRepository | 10 | `rank`/`score` 本地推荐排序；`currentHome`/`refreshHome` 首页推荐；`recordFeedback` 反馈 |
| RecommendationExplanationRepository | 8 | `enrich` 模型生成推荐理由；`normalize/fragment/merge` 解释文案治理；`fallbackParagraph` 无模型兜底 |
| BookRelationRepository | 5 | 跨书关系分析（/v1/book-relations） |
| BookContextSearchRepository | 6 | 书籍作用域检索（`search`/`select`/`mergeSemanticAndFallback`） |
| CitationRepository | 4 | `resolve`：引用 ID → 原始证据详情（溯源） |
| ContextAssembler | 2 | 组装发送给模型的证据上下文 |
| AnswerIntegrityValidator | 1 | 引用必须来自输入证据，防伪造 |
| PersonalizationReadiness | 2 | `isReady`/`requiresTimeline`：个性化门槛 |
| GreetingTemplatePool | 1 | 本地问候模板 |
| ToolKnowledgeCatalog / ToolRegistry | 0/2 | 26 个工具的模型说明（入索引）+ 工具契约表；改动需同步 knowledge-base/tools/TOOL_CATALOG.md |
| UserSettingsStore / EmbeddingSettingsStore / EmbeddedModelInstaller | 3/6/3 | 显示名、本地模型路径、模型安装校验 |
| AiModel | 1 | 供应商注册表（MiMo/DeepSeek/GLM/OpenAI/Anthropic） |
| WeReadCatalogParser | 3 | 书架/笔记 JSON → 实体（纯函数） |

### infrastructure/ — 外部世界适配器

| 文件 | 函数数 | 作用 |
|---|---|---|
| PersonalLibraryAppGraph | 0 | 组合根：一次性 new 出全部依赖；换实现/测试替身只改这里 |
| ai/DirectAiGateway | 9 | `invoke` 逻辑路由分发；`buildRequest`/`openAiBody`/`anthropicBody` 双协议；`ROUTE_PROMPTS` 13 条提示词目录（**拆分候选**：协议 vs 提示词目录） |
| ai/AiGateway | 3 | Retrofit 接口 + app:// 直连 / HTTP 双路径分发（HTTP 路径已无 UI 入口） |
| ai/EmbeddingGateway | 3 | 本机 Gecko embedding 封装 |
| local/AppDatabase | 1 | Room v14、32 实体、13 段手写迁移 |
| local/LibraryDao | 146 | 全部 SQL；按表分组：证据/向量（~20）、会话/引用（~20）、画像（~12）、时间轴/暗线（~25）、书/划线/想法（~25）、推荐（~20）、同步状态/杂项（~16） |
| local/Entities | 38 | 全部实体与查询结果类（EmbeddedSearchItem 等） |
| security/ApiKeyStore | 13 | Keystore AES/GCM：微信读书 Key + 按供应商 AI Key 的存取清；密钥永不回显 |
| weread/WeReadGateway | 3 | 单一 HTTP 端点封装 |

## 6. 模块拆解建议（按耦合度排序）

1. **MainViewModel（62 函数/826 行）是最大拆分点**。它已是五组职责的胶水层：
   建议拆为 `ChatViewModel`（聊天入口组）、`LibraryViewModel`（书/同步组）、
   `GrowthViewModel`（画像/时间轴/推荐组）。设置与格式化助手下沉到 data/。
   拆法：State 合并或每页持有子 ViewModel；feature/ 协调器接口不用动。
2. **XinchenApp（36 Composable/1217 行）按页面拆文件**：每页一个文件（home/、library/、
   timeline/、chat/、profile/、settings/），纯函数（formatYearMonth 等 6 个）移到对应 feature。
   无逻辑风险，纯移动。
3. **DirectAiGateway 拆出 AiPromptCatalog**：`ROUTE_PROMPTS` 13 条提示词目录独立成
   data/ 纯对象，协议层（openAiBody/anthropicBody）留在 infrastructure。这也是 EVALS.md
   提示词评审的落点。
4. **AgentTools（481 行）按工具域拆**：统计类/检索类/画像类/推荐类各自一个 executor，
   ToolRegistry 契约不动；与 STATUS.md“收束 Agent 可见工具为意图域”是同一刀。
5. **TimelineRepository（606 行）拆 parser**：月度小传解析 8 函数 + 暗线解析 5 函数
   独立成 TimelineResponseParser（纯函数），Repository 只留编排和 HTTP。
6. **App 数据库三件套**（Entities 38 类 + LibraryDao 138 函数）按表域拆文件
   （evidence/、conversation/、timeline/、recommendation/），DAO 接口可拆成多个
   interface 由 AppDatabase 实现，Room 支持。字段变更需同步 5 处的债务随之缓解。

拆解顺序建议：3（无依赖，最小）→ 2（纯移动）→ 5、4（有测试护栏）→ 1（最后，需要 Compose 状态方案）。
