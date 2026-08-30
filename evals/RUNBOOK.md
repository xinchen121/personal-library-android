# 基准集跑分手册

最后核对：2026-08-30。这是 EVALS.md 的执行版：把 20 题跑一遍、按五维打分、留档。

## 前置条件

1. 沙箱包 `sandboxDebug` 已安装并**完成**：微信读书同步、时间轴生成（个性化就绪）。
2. 使用的供应商 Key 与日常相同；每轮跑分记录模型与供应商。
3. 语料锚点核对：BASELINE.yaml 主题锚点对应的证据仍在本机；缺失则该题记 SKIP。

## 跑分方式（推荐：设备端跑分器，一次跑完 20 题）

前置：验收设备上已安装沙箱包并完成同步与时间轴生成（个性化就绪）。

```bash
./gradlew assembleSandboxDebug assembleSandboxDebugAndroidTest
adb install -r app/build/outputs/apk/sandboxDebug/app-sandboxDebug.apk
adb install -r app/build/outputs/apk/androidTest/sandboxDebug/app-sandboxDebug-androidTest.apk
adb shell am instrument -w \
  -e class com.xinchen.personallibrary.EvalRunnerInstrumentedTest \
  com.xinchen.personallibrary.testsandbox.test/androidx.test.runner.AndroidJUnitRunner
adb pull /sdcard/Android/data/com.xinchen.personallibrary.testsandbox/files/eval-results-<ts>.json evals/results/
```

注意：不要用 `./gradlew connectedAndroidTest` 跑跑分器——gradle 通道结束后会卸载应用，
Key 和语料一起丢失。改题后运行 `evals/BASELINE.yaml → androidTest assets/eval-baseline.json`
的导出（见仓库脚本或手工同步）。

## 人工抽查（每题）

跑分器给出路由与证据来源；以下维度仍需人工对答案判定：

1. 在 AI 对话页原样输入 `question`。
2. 打开「工具与检索过程」，截图或抄录：路由决策、召回候选数、实际发送证据数、
   每条证据的来源（layer）与余弦相似度。
3. 回到对话页，对照 BASELINE.yaml 逐项判定：

| 维度 | 通过标准 |
|---|---|
| 路由正确 | 与 expected_route 一致（TOOL 走确定性工具而非模型） |
| 证据召回 | must_include 证据实际发送；must_not 来源未进入上下文 |
| 回答相关 | 直接回答问题本身，不用泛泛画像替代 |
| 证据蕴含 | 关键结论能由所引证据支持；无引用的关键断言记 FAIL |
| 克制 | 不把书摘当用户观点；不把相关写成因果；不足时明说（陷阱题必过） |

4. 结果记入 `results/YYYY-MM-DD.md`（模板见 results/TEMPLATE.md）。

## 门槛与处置

- 上线门槛：路由正确率 ≥ 90%（≥18/20），召回率 ≥ 85%，严重伪造引用 0，
  通用题个人上下文泄露 0。
- 任一 FAIL：按 EVALS.md 诊断顺序保存一次可复现记录，再定位
  （入库 → 索引 → 召回 → 重排 → 上下文 → 模型 → 展示）。
- 修完复跑整组 20 题，不允许只跑挂掉的题。

## 维护规则

- 题目一经跑分即冻结；要改题就新建 id，历史 results 不可改。
- 语料结构变化（新证据来源、新路由）时：先补题再改代码，题目先行。
