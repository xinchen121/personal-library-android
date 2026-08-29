# 当前架构

最后核对：2026-08-29。代码入口以 `MainActivity`、`XinchenApp` 和 `MainViewModel` 为准。

## 分层

```text
Compose UI
  MainActivity → XinchenApp → MainViewModel
       ↓
领域协调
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
| 协调 | `ui/MainViewModel.kt` | 当前总协调器；发起同步、索引、检索、Agent、时间轴和推荐 |
| 工具 | `data/ToolRegistry.kt`、`data/AgentTools.kt` | 工具契约、确定性关键词计划、本地执行器、结果验证 |
| 个人理解 | `ProfileRepository.kt`、`TimelineRepository.kt`、`Recommendation*` | 画像、时间轴、暗线、推荐、书关系 |
| 检索 | `LocalAnalysisIndexer.kt`、`LocalEmbeddingRepository.kt`、`RetrievalPolicy.kt` | 证据切分、本机向量、候选筛选和重排 |
| 存储 | `data/local/AppDatabase.kt`、`LibraryDao.kt` | Room v14、迁移、所有本地持久化 |
| AI 与安全 | `remote/DirectAiGateway.kt`、`security/ApiKeyStore.kt` | 按供应商直接请求；Keystore 加密保存 Key |

## AI 问答主链

```text
用户问题
→ ChatRouter
  → 本地模板 / 确定性工具 / 通用模型 / 动态 Agent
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

时间轴链为：`MainViewModel.generateTimeline` → `TimelineRepository.generate` → 月度小传和暗线模型路由 → `timeline_*` Room 表 → 时间轴 UI。

## 网络与密钥

模型请求从手机直达用户选择的供应商端点。`ApiKeyStore` 使用 Android Keystore 的 AES/GCM 包装密钥。微信读书同步仍需要网络和用户自己的微信读书 Key。本机优先不等于离线大模型：AI 生成仍需供应商网络。

## 当前架构债务

- `MainViewModel` 直接构造并协调许多 Repository；它是高扇出的总协调器，应逐步拆出聊天、同步/索引、时间轴刷新协调器。
- 工具注册表包含内部能力和 UI 能力；Agent 可见的工具应继续比内部能力少。
- `DirectAiGateway` 同时承担供应商协议和提示词目录，后续宜拆出 `AiPromptCatalog`。
- Room 是共享数据库；数据字段变更必须同步 Entity、DAO、Migration、Repository、测试与本文件。
