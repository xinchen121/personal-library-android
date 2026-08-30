# 数据与 AI 契约

最后核对：2026-08-29。这里记录跨模块必须保持一致的数据语义；字段真相以 `Entities.kt`、`LibraryDao.kt` 与 Repository 构造的 JSON 为准。

## 证据层次

| 层 | 来源 | 可证明什么 | 不可证明什么 |
|---|---|---|---|
| 原始书籍划线 | `highlight` | 用户保存/关注了书中内容 | 用户认同、情绪、状态或行动 |
| 用户想法 | `reflection`、`thought`、用户消息 | 用户明确表达 | 客观事实之外的因果或人格判断 |
| AI 推断 | `assistant_message`、`INFERENCE` | 可作为待确认线索 | 个人档案事实或决定性证据 |
| 工具说明 | `tool_doc` | App 能力、边界与操作 | 用户事实、书籍事实或画像 |
| 画像 | `profile_claims` | 已确认的稳定背景 | 替代本次问题的原始证据 |

## 检索结果契约

本机检索产生 `LayeredSemanticHit`：

```json
{
  "ownerType": "EVIDENCE|COGNITIVE|PROFILE",
  "ownerId": "本地 ID",
  "content": "片段",
  "bookTitle": "可空",
  "chapterTitle": "可空",
  "layer": "EVIDENCE|OPINION|FACT|INFERENCE|PROFILE|TOOL",
  "status": "CONFIRMED|PENDING|REJECTED",
  "score": 0.0,
  "bookId": "可空"
}
```

检索输入、候选和最终入模证据不是同一个集合：Top 50 → 本地筛选最多 24 → AI 重排最多 12 → 上下文预算内实际发送的条目。

## RAG 请求与回答

`/v1/answer` 的手机端用户消息是下列 JSON 的字符串化结果：

```json
{
  "modelProvider": "xiaomi",
  "query": "用户问题",
  "evidence": [{"evidenceId":"EVIDENCE:123","layer":"...","content":"...","bookTitle":"...","chapterTitle":"..."}],
  "profileClaims": [{"evidenceId":"PROFILE:id","id":"id","statement":"..."}],
  "historySummary": "较早历史摘要",
  "recentMessages": [{"role":"user|assistant","content":"..."}]
}
```

模型必须返回：

```json
{
  "responseMode": "GROUNDED|ANALYTICAL",
  "directAnswer": "直接回答",
  "keyPoints": [{"statement":"判断","citations":[{"evidenceId":"...","reason":"..."}]}],
  "counterEvidence": [],
  "uncertainty": "LOW|MEDIUM|HIGH",
  "followUp": null,
  "inferences": []
}
```

当前校验会拒绝空直接回答、无效引用 ID，以及有证据时无引用的关键点；它**尚不验证**“引用是否真正蕴含结论”。这是 `EVALS.md` 的重点缺口。

## 上下文预算

- 证据：6000 字；画像：2000 字；最近消息：3000 字/最多 12 条；更早摘要：最多 1000 字。
- 单条上下文最长 1200 字。
- 本机 Embedding 文档和问题目前各截取约 200 字；索引分块为 160 字、重叠 40 字。

## 不变量

1. 给模型的引用 ID 必须来自本次输入；模型不得发明 ID。
2. 用户观点、书中观点和 AI 推断不得在传输或展示时混为一类。
3. `PENDING` 推断不得被升级为 `CONFIRMED` 个人事实。
4. 新增 Room 字段必须增加迁移、schema 导出与迁移测试。
5. API Key、原始密钥文本和供应商 Authorization 不得进入数据库、检索片段、日志或文档样例。

## 当前需修复的语义风险

`evidence_chunks` 在部分检索路径会被统一标成 `EVIDENCE/CONFIRMED`，而最终 `/v1/answer` 也未发送完整 `sourceType`、`authorType` 与时间字段。这意味着提示词中的来源约束未总能获得足够结构化输入。任何检索/回答重构应优先解决此问题，并用评测集验证。

## 观点演变（2026-08-30）

- `viewpoint_changes` 表（Room v15）：一次用户裁决 = 一行。`changeType` 取值
  DEEPENED/SHAKEN/REVISED/OVERTURNED/DISMISSED；`old/newFindingId` 指向
  timeline_findings；`reason` 是用户原话（可空）。
- 候选推导是确定性的（ViewpointEvolutionPolicy.candidates）：同一 topic 下最早与
  最近的 finding，字符 bigram Dice 相似度 < 0.72 才成为“可能变化”；已有裁决的
  三元组 (topic, oldFindingId, newFindingId) 不再出现。AI 不生成变化结论。
- 证据展示使用 finding 的 timeline_evidence 关联原文；语义锚点在原始书摘/想法，
  页面必须可回看原文。
