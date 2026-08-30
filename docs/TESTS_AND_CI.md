# 测试、构建与真机验收

最后核对：2026-08-29。

## 自动化命令

在 `android-app/` 目录运行：

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
./gradlew assembleSandboxDebugAndroidTest
```

涉及 Room 迁移、Compose UI 或真实 Android 框架行为时，在连接测试设备后运行：

```bash
./gradlew connectedSandboxDebugAndroidTest
```

Debug APK 输出：`app/build/outputs/apk/debug/app-debug.apk`。

## 现有覆盖层

- 单元测试：路由、工具规划与安全、检索策略、上下文组装、回答完整性、推荐和书关系。
- Instrumentation：Room Migration、工具、微信读书解析、时间轴、首页与 Compose UI。
- 拦截网络测试：直连网关的请求目标与结构化响应解析。

自动测试只能说明实现没有破坏既有契约，不能说明个人化回答足够好；回答质量另见 `EVALS.md`。

## 真机验收清单

不得卸载、清空或覆盖用户已有 App 数据。使用 Debug 或 `sandboxDebug` 的隔离包。

1. 安装 APK，确认已有本地库仍可打开。
2. 在设置中填写一个测试供应商 API Key，确认 Key 不在界面、日志或网络错误中回显。
3. 运行一个通用问题，确认 `AgentTrace` 是通用路径、发送个人证据数为 0。
4. 运行一个个人问题，打开“工具与检索过程”，记录路由、候选、选中证据、引用和最终回答。
5. 运行一个明确工具问题，例如“我有多少本书”，确认走确定性工具而非 RAG。
6. 若本次改动涉及时轴、推荐或暗线，执行对应刷新并核对可点击证据与不足提示。

## CI 现状

GitHub Actions 工作流已就位：[.github/workflows/android.yml](.github/workflows/android.yml)，
门槛即下述最小集合（仓库配置远端后自动生效）。最小 CI 门槛：

```text
testDebugUnitTest + assembleDebug + assembleSandboxDebugAndroidTest + git diff --check
```

## 已知陷阱：connectedAndroidTest 会清空设备端数据

`./gradlew connectedSandboxDebugAndroidTest` 在测试结束后会卸载应用（包括 `sandboxDebug` 隔离包），
Keystore 加密的 API Key、微信读书连接和全部本地数据随之丢失。2026-08-30 已在 Pixel_9 模拟器上实际发生一次。
因此：设备端测试必须运行在专用测试设备或专门创建的 AVD 上，不得与已填写真实 Key 的验收环境混用；
跑完设备端测试后如需继续 AI 验收，必须重新安装并重新填写 Key、重新同步。

真机和真实 API Key 验收不能由 CI 替代，必须单独记录。

## 内置 embedding 模型（assets）

`app/src/main/assets/embedding/` 下的两个文件随 APK 打包（.gitignore 排除，不入 git）：

- `embeddinggemma.tflite`，SHA-256 `37115ef7bff76cd37dd86abe503ff511b1032bf85fc624a85c49c84899e92bc5`
- `sentencepiece.model`，SHA-256 `d6daa52d93d7aad10e8388bd526c4e501d914b47177398d1d9621f1fe48438c7`

校验和与 `EmbeddedModelInstaller` 内置常量一致；新环境获取方式：从 google/embeddinggemma-300m
的 tflite 发布物取对应文件并核对 SHA-256，放入上述目录即可，App 启动时自动安装到 files/embedding。
资产缺失时 App 回退为手动导入，单元测试与 CI 不受影响。
