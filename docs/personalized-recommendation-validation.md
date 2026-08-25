# 个性化推荐交付验收

验收日期：2026-08-25

## 交付范围

- 首页最多展示 3 本“此刻推荐”，包含可解释的当前理由和换一组。
- 书籍详情固定展示关联书籍、关联观点、不同可能性和不确定性。
- AI 支持推荐、解释推荐、查看关联和跨书比较，并携带可信的当前书籍上下文。
- 推荐反馈支持“暂时不看”“不感兴趣”，反馈会持久化并参与下一次重排。
- Worker 校验模型返回的书籍与证据 ID，拒绝模型虚构的候选和引用。

## CodeGraph 审计

- 全项目循环依赖：0。
- 推荐工具调度 `LocalToolExecutor.execute`：复杂度 13。
- 动态 Agent 循环：复杂度 12。
- 推荐数据层没有新增高复杂度热点。
- 当前索引不能稳定解析部分 Kotlin Compose/Room 方法及其测试关系，因此相关覆盖以 Gradle、instrumentation 和真实操作结果为准。
- 后续技术债：拆分 `XinchenApp.kt` 大型 Compose 页面；拆分 Worker 总入口 `fetch`（复杂度 59）。

## 自动测试与构建

- Android：`testDebugUnitTest assembleDebug assembleRelease assembleDebugAndroidTest` 通过。
- Android 设备测试：7/7 通过，包含真实 Room 推荐、反馈持久化和 Compose 首页交互。
- Worker：18/18 测试通过；`wrangler deploy --dry-run` 通过。
- Debug APK：`app/build/outputs/apk/debug/app-debug.apk`。
- Release APK：`app/build/outputs/apk/release/app-release-unsigned.apk`。

## 手动真实流程

1. 使用 3 本书和 5 条划线进入首页，确认最多 3 张解释卡片，点击后能打开对应书籍。
2. 在《Relationship》详情页点击“围绕这本书问 AI”，确认 AI 页面显示可信的当前书籍上下文。
3. 输入 `compare this book with Freedom`：
   - Planner 第 1 步调用 `compare_books`；
   - 工具用时 472ms；
   - 第 2 步读取 Observation 后直接回答；
   - 回答正确比较了“关系中的边界保护自主性”和“自由中的边界使共存成为可能”。
4. 清除当前书籍上下文，输入牛顿第二定律问题：
   - Planner 选择“通用模型回答”；
   - 没有调用个人工具，也没有发送个人证据。
5. 点击“不感兴趣”，首张推荐立即替换，并显示“已记住：不再推荐这本书”。

手动验收使用临时测试数据；验收后已删除临时数据和临时测试代码，并恢复验收前的数据库与私有配置。没有卸载 App，也没有清空用户数据。

## 部署

- Cloudflare Worker 版本：`e2a0cfde-2465-4ab3-9762-415b200bff94`。
- 线上默认模型仍为小米 MiMo；手动 ReAct 验收临时切换到 DeepSeek，随后已恢复原配置。
