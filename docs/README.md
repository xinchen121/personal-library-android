# 个性化图书馆工程文档

最后核对：2026-08-29。本文档目录描述的是当前 Android 应用，而不是历史 Worker 方案。

## 阅读顺序

1. [PRODUCT.md](PRODUCT.md)：产品要解决的问题、成功标准与不可违背的体验边界。
2. [ARCHITECTURE.md](ARCHITECTURE.md)：当前代码如何实现产品目标，以及主要调用链。
3. [DATA_CONTRACTS.md](DATA_CONTRACTS.md)：原始记录、证据、检索、提示词和回答之间的数据契约。
4. [ADR.md](ADR.md)：关键架构为何采用当前做法。
5. [STATUS.md](STATUS.md)：已经完成、已验证、尚未完成与下一步。
6. [CODE_MAP.md](CODE_MAP.md)：入口→模块→函数级结构拆解图，模块拆解决策用。
7. [CODE_GRAPH.md](CODE_GRAPH.md)：代码地图、CodeGraph 使用方式和当前索引状态。
8. [TESTS_AND_CI.md](TESTS_AND_CI.md)：自动测试、构建、真机验收与 CI 缺口。
9. [EVALS.md](EVALS.md)：个人化回答质量如何被评测，而不只看能否编译。

项目级约束仍以仓库根目录的 `AGENTS.md` 为准。工具的面向模型说明以根目录 `knowledge-base/tools/TOOL_CATALOG.md` 与 Android 的 `ToolKnowledgeCatalog.kt` 为准；修改工具时必须同步三处。

## 维护规则

- 改变用户价值、非目标或成功标准：更新 `PRODUCT.md`。
- 改变模块边界、路由、网络或存储流：更新 `ARCHITECTURE.md`。
- 改变 Room 字段、证据语义、提示词输入/输出 JSON：更新 `DATA_CONTRACTS.md`。
- 做出难以回滚的技术选择：追加 `ADR.md`。
- 完成阶段、发现阻塞或形成新验证证据：更新 `STATUS.md`。
- 改变测试命令、CI、真机验收流程：更新 `TESTS_AND_CI.md`。
- 改变 AI 路由、检索、模型、提示词或质量阈值：更新 `EVALS.md`。

这些是“随代码更新的短文档”，不是替代源码的第二份实现。每个结论应链接到代码入口、测试或可复现命令。
