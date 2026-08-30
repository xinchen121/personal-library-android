# 当前架构

最后核对：2026-08-29。代码入口以 `MainActivity`、`XinchenApp` 和 `MainViewModel` 为准。

## 分层

```text
Compose UI
  MainActivity → XinchenApp → MainViewModel
       ↓
业务协调
  ChatCoordinator / LibraryCoordinator / TimelineCoordinator / RecommendationCoordinator
       ↓
领域策略与数据能力
  ChatRouter / AgentPlanner / TimelineRepository / RecommendationRepository
       ↓
数据与本机能力
  LibraryRepository / LocalAnalysisIndexer / LocalEmbeddingRepository / Room
       ↓
外部适配器
  WeReadGateway / DirectAiGateway / Android Keystore
```

| 层 | 关键位置 | 职责 |
|---|---|---|
| UI | `MainActivity.kt`、`ui/XinchenApp.kt` | 页面、导航、展示回答/引用/检索/工具轨迹 |
| Feature | `feature/chat`、`feature/library`、`feature/timeline`、`feature/recommendation` | 按业务流程编排聊天入口/执行、书库同步/索引、画像+时间轴、推荐解释与反馈 |
| UI 协调 | `ui/MainViewModel.kt` | Compose 状态、生命周期和 UI 模型映射；不再包含 RAG、Agent 循环或确定性工具计划 |
| 组合根 | `infrastructure/PersonalLibraryAppGraph.kt` | 集中创建 Android Keystore、Room、网关、Repository 与 Coordinator；不引入 DI 框架 |
| 工具 | `data/ToolRegistry.kt`、`data/AgentTools.kt` | 工具契约、确定性关键词计划、本地执行器、结果验证 |
| 个人理解 | `ProfileRepository.kt`、`TimelineRepository.kt`、`Recommendation*` | 画像、时间轴、暗线、推荐、书关系 |
| 检索 | `LocalAnalysisIndexer.kt`、`LocalEmbeddingRepository.kt`、`RetrievalPolicy.kt` | 证据切分、本机向量、候选筛选和重排 |
| 存储适配 | `infrastructure/local/AppDatabase.kt`、`LibraryDao.kt` | Room v14、迁移、所有本地持久化 |
| 外部 AI、微信读书与安全 | `infrastructure/ai/DirectAiGateway.kt`、`infrastructure/weread/WeReadGateway.kt`、`infrastructure/security/ApiKeyStore.kt` | 按供应商直接请求、微信读书连接；Keystore 加密保存 Key |

## AI 问答主链

```text
用户问题
→ ChatCoordinator
  → 本地模板 / 确定性工具 / 通用模型 / 动态 Agent
→ ChatExecutionCoordinator
  → 有界三步 Agent、工具执行、个人 RAG、模型回答
→ ChatToolFacade（确定性工具时）
  → 同步、画像、时间轴、向量重建、模型切换的业务副作用
→ ChatHistoryRepository
  → 将回答、分段结论和可验证引用写入当前 Room 会话
  → 个人 RAG（必要时）
  → 本机语义检索 Top 50
  → RetrievalPolicy 至多 24 候选
  → 模型重排至多 12 条
  → ContextAssembler 组装证据、画像、历史
→ DirectAiGateway
→ AnswerIntegrityValidator
→ Room 保存对话、回答分段与引用
→ Compose 展示并允许打开原始证据
```

通用问题走 `/v1/agent/general`，只发送问题；个人 RAG 走 `/v1/answer`；动态 Agent 先走 `/v1/agent/step`，最多三步后用 `/v1/agent/final` 整理 Observation。

## 数据生成链

```text
微信读书/手动记录/对话
→ LibraryRepository
→ LocalAnalysisIndexer
→ evidence_chunks + cognitive_records
→ LocalEmbeddingRepository
→ embedding_records
→ 检索、画像、时间轴、推荐
```

观点演变链为：`MainViewModel.refreshViewpoints` → `ViewpointEvolutionRepository.snapshot`
→ `ViewpointEvolutionPolicy.candidates`（确定性配对）→ 时间轴页“观点演变”分段 →
用户确认 → `viewpoint_changes` 表。召回卡为 `DailyRecallPolicy.pick`（纯函数）在
首页每日轮换呈现一条旧记录，不经过模型。

时间轴链为：`MainViewModel.generateTimeline` → `TimelineCoordinator.generate` → `ProfileRepository.updateProfile` + `TimelineRepository.generate` → 月度小传和暗线模型路由 → `timeline_*` Room 表 → 时间轴 UI。

## 网络与密钥

模型请求从手机直达用户选择的供应商端点。`ApiKeyStore` 使用 Android Keystore 的 AES/GCM 包装密钥。微信读书同步仍需要网络和用户自己的微信读书 Key。本机优先不等于离线大模型：AI 生成仍需供应商网络。

## 当前架构债务

- `MainViewModel` 已把聊天入口策略、RAG、三步动态 Agent 和确定性工具计划交给 `feature/chat`；它保留的是把 Feature 的纯 Kotlin 结果/过程事件映射到 Compose 状态，以及专属工具的 UI 副作用。
- `ChatHistoryRepository` 现在拥有回答的持久化映射：工具结果最多写入 16 条证据引用，结构化回答仅持久化实际召回到的引用；活动会话和 Room 原子写入仍由 `LibraryRepository` 保持。
- `ChatToolFacade` 现在拥有确定性工具的业务执行；`MainViewModel` 只将模型切换和时间轴提示两个结果映射为 Compose 状态。动态 Agent 仍只能调用 `ToolRegistry.dynamicDefinitions` 中的只读工具。
- `PersonalLibraryAppGraph` 是唯一的手写依赖组合点；替换 Room、供应商网关或测试替身时，应改这里，而不是再次在 `MainViewModel` 中直接构造依赖。
- `infrastructure/` 只放 Android/网络/密钥等外部世界适配器及组合根；`data/` 保留 Repository、检索和业务数据策略，避免把领域逻辑挪成基础设施。
- 工具注册表包含内部能力和 UI 能力；Agent 可见的工具应继续比内部能力少。
- `DirectAiGateway` 同时承担供应商协议和提示词目录，后续宜拆出 `AiPromptCatalog`。
- Room 是共享数据库；数据字段变更必须同步 Entity、DAO、Migration、Repository、测试与本文件。
