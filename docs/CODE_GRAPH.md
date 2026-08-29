# 代码地图与 CodeGraph

最后核对：2026-08-29。

## 人工核对的高层入口

```text
MainActivity.onCreate
→ XinchenApp
→ MainViewModel
  ├─ LibraryRepository / Room / WeReadGateway
  ├─ LocalAnalysisIndexer / LocalEmbeddingRepository
  ├─ ChatRouter / AgentRepository / LocalToolExecutor
  ├─ ProfileRepository / TimelineRepository
  └─ RecommendationRepository / BookRelationRepository
```

重要符号：

- UI 入口：`MainActivity.kt`、`ui/XinchenApp.kt`
- 总协调器：`ui/MainViewModel.kt`
- 路由与工具：`data/ChatRouter.kt`、`data/AgentTools.kt`、`data/ToolRegistry.kt`
- AI 适配：`data/remote/DirectAiGateway.kt`
- 数据与检索：`data/local/AppDatabase.kt`、`LibraryDao.kt`、`LocalAnalysisIndexer.kt`、`LocalEmbeddingRepository.kt`

## CodeGraph 使用规则

每个开发阶段：

1. 开始前查入口、依赖图与相关测试。
2. 改核心符号前查调用方/影响面。
3. 提交前查复杂度、循环依赖和测试缺口。
4. Kotlin/Compose 图不完整时，用 `rg`、源码调用点和 Gradle 测试补足，不得把“0 节点”误报为无依赖。

## 本次文档阶段的结果

当前 CodeGraph 工作区返回 **0 节点**，并提示需重新索引。因此本次代码地图基于源码入口与调用点核对；循环依赖、复杂度与影响面不能视作已由图谱验证。

重新索引后，应优先检查：

- `MainViewModel` 的依赖扇出和复杂度；
- `executePersonalRag`、`executeDynamicAgent`、`executeAgentTool` 的调用面；
- `DirectAiGateway` 与 `TimelineRepository` 的相关测试；
- Android UI 路由到 `semanticSearch` 的可达性。
