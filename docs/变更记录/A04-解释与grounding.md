# A04 解释与 grounding 变更记录

> 需求依据：[需求规格说明书](../需求/需求规格说明书.md) FR-AI-07、FR-AI-08、NFR-03
> 计划文档：[A04-解释与grounding-计划书.md](../计划/A04-解释与grounding-计划书.md)
> 完成日期：2026-12-17｜负责人：甲包

## 交付内容

| 模块 | 文件 | 作用 |
| --- | --- | --- |
| 解释服务 | `service/ai/explain/AiExplainService` | 读取默认模型、调用模型生成逐件解释、解析输出并做 grounding，不合格整段回退模板 |
| grounding | `service/ai/explain/ExplanationGrounding` | 事实清单校验：槽位完整性、型号/数字、单句与长度、购买承诺 |
| 结果对象 | `service/ai/explain/ExplainOutcome` | 解释后的方案列表与回退标记 |
| 推荐接线 | `AiRecommendationService` | R04 生成方案后调用解释服务；响应新增 `explanationFallback`、`explanationNotice` |
| 响应 DTO | `AiRecommendResponse` | 新增解释降级字段；解析 `fallback` 语义不变 |
| 提示词 | `AiPromptDefaults`、V5 迁移（MySQL/H2） | EXPLAIN 默认提示词改为 JSON 输出要求，v2 启用、v1 停用 |
| 页面 | `static/js/ai.js` | 方案卡片渲染逐件型号、价格、理由；显示解释降级提示 |

## 实现要点

### 1. 调用与失败隔离

- 仅在确认生成、R04 返回非空方案时执行；每套方案一次 `LlmTransport.chat()`（最多 3 次），使用默认 `ai_config` 的 baseUrl/model/key/温度/超时。
- 系统提示词取启用中的 EXPLAIN 版本（A07），读取失败回退内置默认。
- 无配置、无 Key、解密失败、超时、HTTP 错误、非法输出均不抛给用户，保留 R04 模板解释并置 `explanationFallback=true`。

### 2. grounding 校验（FR-AI-07）

- 事实清单来自当前方案 `picks`（品牌、型号、价格、性能分）与总价；其他方案或库外型号均会被拦截。
- 不通过条件：槽位缺失/多余、非单句、超 80 字、含字母数字混合的清单外型号、未带单位的清单外 3–5 位数字、含购买承诺词；任一槽位不通过则整套方案整段回退模板。
- 文案提及事实价格/性能分或带单位的数字（如“5000 元”）视为合法事实。

### 3. 页面

结果区按 3 套卡片展示综合分、总价与逐槽位型号/价格/理由，参考价标注；`explanationFallback` 为 true 时提示“部分选型理由使用模板文案”。

## 测试

| 测试类 | 覆盖 |
| --- | --- |
| ExplanationGroundingTest（8） | 合法文案、库外型号、未知数字、带单位数字、购买承诺、缺槽位、多槽位、多句 |
| AiExplainServiceTest（7） | 合法 JSON/行格式替换模板、库外型号整段回退、非法输出、调用异常、无配置不调用模型、启用自定义 EXPLAIN 提示词 |
| 既有测试 | `AiRecommendationServiceTest`、`AiApiRecommendTest`、`AiPromptServiceTest`、`LlmParserTest` 等回归通过 |

`mvn clean package`：413 个测试全部通过。

## 尚未完成

| 项 | 归属 |
| --- | --- |
| 真实模型端到端验证（需配置 AI_KEY_SECRET 与默认模型） | 联调 |
| 解释调用单独记调用日志（当前沿用每条请求一条日志口径） | 后续可选 |
| 改配页与保存入口交互 | B01/B02 |

## 修订记录

| 版本 | 日期 | 内容 |
| --- | --- | --- |
| v1.0 | 2026-12-17 | 解释调用、grounding 校验、模板整段回退、页面渲染与 V5 提示词迁移 |
