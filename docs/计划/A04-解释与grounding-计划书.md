# A04 解释与 grounding 计划书

> 版本：v1.0｜日期：2026-12-17
> 需求依据：[需求规格说明书](../需求/需求规格说明书.md) FR-AI-07、FR-AI-08、NFR-03
> 任务编号：A04｜负责人：甲包
> 前置：R04 已合并（PR #52，提供 RecommendedBuild 与模板解释）、A07 已合并（PR #47，提示词版本）、A03 降级、A05 调用日志
> 状态：实施完成（随代码同一 PR 提交）

## 1. 范围

### 1.1 本任务做什么

| 内容 | 需求来源 |
| --- | --- |
| R04 推荐结果（最多 3 套）生成后，用模型为每件配件生成 1 句中文选型理由 | FR-AI-07 |
| 解释提示词取 `ai_prompt` 中启用的 EXPLAIN 版本（A07），失败时回退内置默认 | FR-AD-09 |
| grounding 校验：文案中的型号必须存在于该方案事实清单，含库外/他方案型号、购买承诺、缺槽位等，否则该方案整段回退 R04 模板文案 | FR-AI-07 |
| 无模型配置、无 Key、超时、HTTP 错误、非法输出均不抛给用户，保留模板解释并在响应中标记 `explanationFallback` | FR-AI-08、NFR-02 |
| 页面结果区展示每件配件、价格、理由与方案总分；解释降级时有提示 | FR-AI-07 |

### 1.2 本任务不做什么

| 不做 | 归属 |
| --- | --- |
| 推荐组合搜索、评分排序、无解判断（保持 R04） | 丙 R01–R04 |
| 解析阶段的 fallback 语义（`fallback` 字段只表示解析降级，不因解释降级改变） | A03 |
| 把解释调用写入 `ai_call_log` 新行（表无调用类型列，沿用 A05 每条用户请求一条日志口径） | A05 |
| 修改推荐结果结构 `RecommendedBuild`（只在 `explanations` 中替换文案） | R04 |

## 2. 设计决策

### 2.1 新包 `service/ai/explain`

| 类 | 职责 |
| --- | --- |
| `AiExplainService` | 读取默认模型配置、枚举 EXPLAIN 提示词、按方案调用模型、解析并校验，返回替换后的方案列表与降级标记 |
| `ExplanationGrounding` | 纯函数 grounding 校验：事实清单取方案 `picks` 的品牌/型号/价格/性能分 |
| `ExplainOutcome`（record） | `builds`（模型或模板解释后的方案）与 `fallback`（是否有方案回退模板） |

### 2.2 模型调用与会话

- 仅当已确认生成、R04 返回非空方案时调用；每套方案一次 `LlmTransport.chat()`（最多 3 次），使用默认 `ai_config` 的 baseUrl/model/key/温度/超时。
- 系统提示词：`AiPromptService.getActiveContent("EXPLAIN")`，无提示词服务或读取失败用 `AiPromptDefaults.EXPLAIN`。
- 用户提示词：需求摘要 + 方案事实清单（槽位、品牌、型号、价格、价格状态、性能分、模板解释、总价、综合分）的 JSON 文本，要求模型只输出 JSON 对象，键为槽位枚举名，值为一句理由。
- 不把密钥、响应体全文写入日志；失败只记 WARN 级别的原因摘要。

### 2.3 解释解析

支持两种输出（兼容后台自定义提示词）：
1. JSON 对象，键为枚举名（CPU、MOTHERBOARD…）或中文标签（CPU、主板、内存、显卡、硬盘、电源、机箱、散热器、显示器），值为非空字符串；
2. 每行“类目：理由”（中英文冒号均可），类目为枚举名或中文标签。

方案中每个槽位都必须拿到解释；缺任一槽位、出现方案外槽位均视为本方案不合格，整段回退模板。

### 2.4 grounding 规则（整段回退条件）

| 检查 | 不通过判定 |
| --- | --- |
| 完整性 | 缺任意选中槽位的解释，或出现方案外槽位 |
| 单句性 | 含换行或多于一个句末标点（。！？!?），长度 > 80 字符 |
| 事实清单型号 | 文案中出现的字母数字混合型号 token（如 4060、RTX4090、B760M、i5-12400F）不在该方案事实清单（品牌/型号/拆分词）中 |
| 替身数字型号 | 文案中 3~5 位纯数字不在事实数字集合（价格整数、性能分、总价、型号数字段）中，且未带货币/容量/功率等单位后缀 |
| 购买承诺 | 含“保证、绝对、必买、闭眼入、百分百、100%、稳赚、必赚、无条件”等承诺词 |

事实清单仅来自当前方案的 `picks` 与总价，其他方案或库内存在但不在本方案的型号同样会被拦下。规则偏严时保守回退模板，满足“否则整段回退模板文案”。

### 2.5 服务接线与响应

`AiRecommendationService` 注入 `AiExplainService`（旧 4 参/3 参构造保留，可为 null）：生成方案后调用 `explain(requirement, builds)`，用返回的方案替换 `response.builds`。响应新增：

| 字段 | 说明 |
| --- | --- |
| `explanationFallback` | 布尔；有任一方案解释回退模板时为 true，空方案时不置 true |
| `explanationNotice` | 降级说明文案；正常为 null |

`fallback` 字段语义不变（解析降级），避免破坏 A03 既有测试与页面横幅逻辑。

### 2.6 提示词种子

新增 V5 成对迁移（MySQL / H2）：将 EXPLAIN 旧版启用置 0，并插入 EXPLAIN v2（JSON 输出要求，启用）；`AiPromptDefaults.EXPLAIN` 同步更新。PARSE 提示词不受影响。

### 2.7 页面

更新 `static/js/ai.js` 的 `renderBuilds`：以 DOM + `textContent` 渲染每套方案卡片（总价、综合分、逐槽位型号与价格、参考价标记、选型理由），无方案时保留无解提示；`explanationFallback` 为 true 时在卡片区提示“部分选型理由使用模板文案”。

## 3. 改动文件

| 类型 | 文件 | 改动 |
| --- | --- | --- |
| 新增 | `service/ai/explain/AiExplainService.java` | 解释调用、解析、grounding、降级 |
| 新增 | `service/ai/explain/ExplanationGrounding.java` | 纯函数 grounding 校验 |
| 修改 | `service/ai/AiRecommendationService.java` | 生成方案后替换解释，写入 explanationFallback/Notice |
| 修改 | `service/ai/dto/AiRecommendResponse.java` | 新增 explanationFallback、explanationNotice |
| 修改 | `service/ai/AiPromptDefaults.java` | EXPLAIN 默认提示词改为 JSON 输出要求 |
| 新增 | `db/migration/V5__seed_explain_prompt.sql`、`db/migration-h2/V5__seed_explain_prompt.sql` | EXPLAIN v2 启用、v1 停用 |
| 修改 | `static/js/ai.js` | 方案卡片与逐件理由渲染、解释降级提示 |
| 新增/修改 | 测试 | grounding 单测、解释服务测试、推荐服务解释接线测试 |

## 4. 测试方案

| 场景 | 预期 |
| --- | --- |
| 模型返回合法 JSON 且仅引用事实清单 | 采用模型解释，fallback=false |
| 模型解释含库外型号（RTX 4090 / 4060） | 整段保留模板解释，fallback=true |
| 模型解释引用其他方案的型号 | 整段回退模板，fallback=true |
| 缺槽位、多槽位、多句、含购买承诺 | 整段回退模板，fallback=true |
| 文案提到事实价格/性能数字或“5000元” | 视为合法事实，不误伤 |
| 非法 JSON、超时、401/429/5xx | 回退模板，不抛异常 |
| 无模型配置 / 无 Key / 解密失败 | 不调用 transport，回退模板 |
| 多方案部分成功 | 成功方案用模型解释，失败方案用模板，fallback=true |
| 提示词服务启用自定义 EXPLAIN | 模型收到的 systemPrompt 为启用版本 |
| 推荐服务接线 | 模型解释替换 response.builds[].explanations；失败保留模板并置 explanationFallback；parse 的 fallback 语义不变 |
| 回归 | R04/A07/A03/A05 既有测试全部通过，`mvn clean package` 全绿 |

## 5. 风险与待确认

| # | 问题 | 建议 |
| --- | --- | --- |
| 1 | 解释调用是否单独记调用日志 | 表无调用类型列，本任务不新增行；避免破坏 A05 每条请求一条的统计口径，如需可后续加列 |
| 2 | grounding 按 token 规则判定，可能误伤提及规格词（DDR5/1TB）的文案 | 保守整段回退模板，符合 FR-AI-07“否则整段回退”；可随事实清单扩展放宽 |
| 3 | 每套方案一次模型调用（最多 3 次）增加延迟 | 有超时配置，失败独立回退；NFR-01 性能指标已暂缓 |
| 4 | EXPLAIN v1 停用、v2 启用 | 通过 V5 迁移变更，历史 v1 保留可回滚 |

## 6. 完成标志

- [ ] 推荐方案逐件理由优先来自模型，且经 grounding 校验
- [ ] 任一项 grounding 不通过或模型不可用时整段回退 R04 模板，不向用户报错
- [ ] 页面展示逐件理由与解释降级提示
- [ ] `mvn clean package` 全绿
- [ ] 变更记录与进度表随 PR 更新

## 7. 修订记录

| 版本 | 日期 | 内容 |
| --- | --- | --- |
| v1.0 | 2026-12-17 | 初稿。解释调用、grounding 规则、降级策略、V5 提示词迁移与测试方案 |
