# 代码地图与 CodeGraph

最后核对：2026-08-29。

## 人工核对的高层入口

```text
MainActivity.onCreate
→ XinchenApp
→ MainViewModel
  → PersonalLibraryAppGraph
    ├─ Room / Android Keystore / AI 与微信读书网关
    ├─ Repository、检索与工具执行器
    └─ 四个 Feature Coordinator
```

重要符号：

- UI 入口：`MainActivity.kt`、`ui/XinchenApp.kt`
- 总协调器：`ui/MainViewModel.kt`
- 路由与工具：`data/ChatRouter.kt`、`data/AgentTools.kt`、`data/ToolRegistry.kt`
- 基础设施适配：`infrastructure/ai/DirectAiGateway.kt`、`infrastructure/weread/WeReadGateway.kt`、`infrastructure/security/ApiKeyStore.kt`
- 数据与检索：`infrastructure/local/AppDatabase.kt`、`LibraryDao.kt`、`data/LocalAnalysisIndexer.kt`、`LocalEmbeddingRepository.kt`

## CodeGraph 使用规则

每个开发阶段：

1. 开始前查入口、依赖图与相关测试。
2. 改核心符号前查调用方/影响面。
3. 提交前查复杂度、循环依赖和测试缺口。
4. Kotlin/Compose 图不完整时，用 `rg`、源码调用点和 Gradle 测试补足，不得把“0 节点”误报为无依赖。

## 2026-08-29 Feature Coordinator 与目录重构的结果

当前 CodeGraph 工作区仍没有可调用的已索引图谱（此前记录为 **0 节点**，本次会话也没有暴露 CodeGraph MCP）。因此本次代码地图基于源码入口与调用点核对；循环依赖、复杂度与影响面不能视作已由图谱验证。

本次源码调用链核对：

```text
MainViewModel
  → PersonalLibraryAppGraph
    → Room / Android Keystore / direct AI gateway / feature coordinators
  → ChatCoordinator.prepare → ChatRouter / GreetingTemplatePool
  → ChatExecutionCoordinator → LocalEmbeddingRepository / ProfileRepository / AgentRepository / LocalToolExecutor
  → ChatToolFacade → LibraryCoordinator / TimelineCoordinator / ProfileRepository / LocalToolExecutor
  → ChatHistoryRepository → LibraryRepository.saveConversationExchange → Room 会话、引用、回答分段表
  → LibraryCoordinator → LibraryRepository / LocalEmbeddingRepository / ApiKeyStore
  → TimelineCoordinator → ProfileRepository + TimelineRepository
  → RecommendationCoordinator → RecommendationRepository + RecommendationExplanationRepository
```

目录迁移后的边界：Room/DAO 位于 `infrastructure/local`，AI 协议位于 `infrastructure/ai`，微信读书连接位于 `infrastructure/weread`，密钥保存位于 `infrastructure/security`；Repository、检索和业务策略仍在 `data`。

对应回归测试：`feature/chat/ChatCoordinatorTest.kt` 覆盖问候模板、通用问题和“缺少时间轴时不能执行个性化流程”的边界；`ChatExecutionReadinessTest.kt` 覆盖本地模型缺失与空向量索引必须在检索前阻断的边界；`ChatHistoryRecordsTest.kt` 覆盖工具引用上限及过滤模型编造 citation ID 的持久化边界；`ChatToolModelSelectionTest.kt` 覆盖模型切换命令识别和未知模型拒绝。

重新索引后，应优先检查：

- `MainViewModel` 的依赖扇出和复杂度；
- `executePersonalRag`、`executeDynamicAgent`、`executeAgentTool` 的调用面；
- `DirectAiGateway` 与 `TimelineRepository` 的相关测试；
- Android UI 路由到 `semanticSearch` 的可达性。

## 2026-08-30 修复记录

- 根因：会话启动时 codegraph-server 无持久化索引，从零索引+嵌入超过客户端默认 30s 超时，
  工具未注册。
- 修复：`codegraph-server --watch --workspace <android-app>` 守护进程完成索引并持久化
  （1416 节点 / 1274 边 / 660 符号向量 → graph.db），MCP 握手验证返回 17 个 graph 工具；
  用户配置增加 `timeoutMs: 60000`。重启会话后工具可用；watcher 停止后下次启动会增量
  加载持久化图。
