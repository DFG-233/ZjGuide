# A01 AI 输入页 变更记录

> 需求依据：[需求规格说明书](../需求/需求规格说明书.md) FR-AI-01、FR-AI-02、FR-AI-04
> 计划文档：[A01-AI输入页-计划书.md](../计划/A01-AI输入页-计划书.md)
> 完成日期：2026-12-08｜负责人：甲包

## 交付内容

| 层 | 文件 | 作用 |
| --- | --- | --- |
| DTO | `AiRequirement` | 结构化需求，A01/A02/丙 R01 的共同契约 |
| DTO | `AiRecommendRequest` / `AiRecommendResponse` | 请求与响应 |
| 服务 | `AiRecommendationService` | 解析、补全检测、阶段推进 |
| 服务 | `AiCallLogRecorder` | 调用日志埋点（A05 补充字段） |
| 接口 | `AiApi` | `POST /api/ai/recommend` |
| 页面 | `ai.html` | 三段式：输入 → 确认 → 结果 |
| 脚本 | `ai.js` | 字数统计、示例填充、防重复、错误处理 |

## 三段式流程

```
输入自然语言
   ↓ POST /api/ai/recommend  { text }
返回 NEED_MORE_INFO  → 提示补全缺失项
     或 CONFIRMED     → 回显需求，可编辑
   ↓ POST /api/ai/recommend  { requirement }
返回 RECOMMENDED     → 展示方案
```

**为什么分两步**：一步到位会使用户无法纠正 AI 的误判，例如把"打游戏"理解成"办公"。

## 关键设计

### `missingFields` 让"提示补全"变成明确数据

`confidence` 是连续值，无法直接表达"缺什么"；
把它拆成字段名列表后，页面可以精准高亮对应输入框，也直接支撑验收第 14 条
"不擅自填入预算"。

### `stage` 三态驱动页面

| stage | 页面行为 |
| --- | --- |
| NEED_MORE_INFO | 显示缺失项，标红对应输入框 |
| CONFIRMED | 展示可编辑的需求表单 |
| RECOMMENDED | 切换到位方案列表 |

### `fallback` 提前预留

A01 固定为 `false`，A03 降级时置 `true`。
页面已写好降级横幅，A03 不需要再改前端。

## 过程中发现并修复的问题

### 1. 显卡型号被误判为预算

最初用数值区间过滤：1000~100000，结果为 4060 是显卡型号却被当成预算。
把下限改成 2000 **没有解决问题**——4060 本来就大于 2000，是我的判断失误。

**真正的解决办法是看上下文**：

| 判定依据 | 示例 |
| --- | --- |
| 带单位 | "5000元"、"1万"、"6千" |
| 附近有预算词 | "预算5000"、"5000以内"、"5000左右" |
| 两者都没有 | "4060显卡" → 不识别为预算 |

实测结果：

```
"想要4060显卡" → null  ✓
"4060"         → null  ✓
"预算5000"     → 5000  ✓
"5000以内"     → 5000  ✓
```

**教训**：数值区间不能区分语义，必须结合上下文。单纯调参数掩盖了问题。

### 2. 日志写入违反非空约束

用户直接提交结构化需求时没有原始文本，`request_text` 为 NOT NULL 导致插入失败。
已用占位符 "&#91;结构化需求提交&#93;" 兜底。

## 测试

| 测试类 | 数量 |
| --- | --- |
| AiRecommendationServiceTest | 14 |
| 既有测试 | 92 |
| **合计** | **106，全部通过** |

覆盖：预算解析（含单位与型号排除）、用途识别、分辨率识别、显示器偏好、
缺项检测、确认后生成、匿名不落日志、正常落日志。

## 端到端验证

```
未登录 GET  /ai                 302 → /login?returnUrl=/ai
未登录 POST /api/ai/recommend   401 {"code":401}
登录后 GET  /ai                 200
完整输入                        stage=CONFIRMED, budget=5000, purpose=OFFICE
信息不足输入                    stage=NEED_MORE_INFO, missing=[budget,purpose]
```

## 与前端 / 中文计数的处理

JavaScript 的 `str.length` 对 emoji 计 2，与用户直觉不符。
前端用 `Array.from(str).length` 按码点计数；
服务端用 Bean Validation 的 `@Size(max=500)` 兜底。

## 尚未完成

| 项 | 归属 |
| --- | --- |
| 真实模型解析 | A02 |
| 无 Key / 超时的降级 | A03 |
| tokens、延迟等日志字段 | A05 |
| 真实方案生成 | 丙 R04 |
| 逐件解释 | A04 |

**当前方案区域为占位提示**，等丙 R04 完成后接入。

## 对后续任务的影响

| 任务 | 可复用的部分 |
| --- | --- |
| A02 | 直接替换 `AiRecommendationService.parse()`，其余流程不变 |
| A03 | 设置 `response.fallback = true`，页面横幅已就绪 |
| A05 | `AiCallLogRecorder` 已建好调用点 |
| 丙 R01/R04 | `AiRequirement` 是候选筛选的输入结构 |

## 修订记录

| 版本 | 日期 | 内容 |
| --- | --- | --- |
| v1.0 | 2026-12-08 | 页面、接口、桩解析完成；方案生成为占位 |
