# AI 调用可靠性与配置引导修复 变更记录

> 需求依据：[需求规格说明书](../需求/需求规格说明书.md) FR-AI-08、FR-AD-08、NFR-08
> 缺陷来源：测试人员《AI 模块现状与测试缺陷报告（临时）》D1～D6
> 完成日期：2026-12-23｜负责人：甲包
> 关联 PR：#80

## 交付内容

| 编号 | 缺陷 | 修复要点 | 涉及文件 |
| --- | --- | --- | --- |
| D1 | HttpClient 撞上不可达 IP 后不换地址重试 | 传输层改用 OkHttp，按 DNS 结果逐个地址回退 | `llm/HttpLlmTransport`、`pom.xml` |
| D2 | 缺 `AI_KEY_SECRET` 无前置提示 | 新增状态接口，配置页常驻告警并给出设置方法 | `AiConfigApi`、`AiConfigStatus`、`ai-config.html/js` |
| D3 | 首个配置默认不生效且无提示 | 无默认配置时首个配置自动设默认；页面区分提示 | `AiConfigService`、`admin-ai-config.js` |
| D4 | 调用日志无页面入口 | 新增 `/admin/ai-logs` 日志页与三处入口 | `AdminPageController`、`ai-logs.html`、`admin-ai-logs.js`、`nav.html`、`dashboard.html` |
| D5 | 失败原因粒度过粗 | `LlmException` 增加 `FailureKind` 分类 | `llm/LlmException`、`llm/HttpLlmTransport` |
| D6 | 连通性测试沿用 20s 调用超时 | 测试固定 5 秒超时 | `AiConfigService` |

## 关键实现说明

### 1. D1：为什么必须换客户端

实测结论（2026-12-23，本机 JDK 21）：

| 客户端 | 首个 IP 不可达时 | 结果 |
| --- | --- | --- |
| JDK `HttpClient` | 等满 `connectTimeout` 后直接失败，不换地址 | 3084ms 失败 |
| OkHttp | 连接超时后回退到第二个 IP | 2056ms 成功 |

查阅 JDK 源码确认：`PlainHttpConnection.canRetryConnect` 仅对 `ConnectException` 且首次尝试时重试，且重试使用同一地址；连接超时抛出的是 `HttpConnectTimeoutException`，连重试都不触发。因此这是库能力限制，无法通过调参解决。

**引入依赖**：`com.squareup.okhttp3:okhttp`（Spring Boot 父 POM 管理版本 4.12.0，含 `okio`）。连接超时 5 秒；单次调用总超时与读超时仍取配置值。

### 2. D2：状态接口不泄露敏感信息

`GET /admin/api/ai-configs/status` 只返回 `{ keySecretConfigured: boolean }`，由 `ApiKeyCipher.isAvailable()` 派生，不含密钥、密文或其派生信息；与其他 `/admin/api/**` 一样受 `AdminInterceptor` 保护（游客 401、普通用户 403）。

### 3. D3：默认配置的唯一性

`create()` 在事务内先统计 `is_default=1` 的记录数，为 0 时把新配置置 1，否则置 0。与既有 `setDefault()` 的「先清其他再设目标」互补，任一时刻正常路径下默认配置不超过一条。

**行为变更**：原先固定 `is_default=0`，现首个配置自动为默认。已有默认配置的库不受影响。

### 4. D5：失败分类口径

| `FailureKind` | 触发条件 | 面向用户的文案 |
| --- | --- | --- |
| `DNS` | `UnknownHostException` | 模型调用失败：DNS 解析失败，域名无法解析 |
| `CONNECT` | `ConnectException` / `NoRouteToHostException` / 其他 `IOException` | 模型调用失败：无法连接服务器 |
| `TLS` | `SSLHandshakeException` | 模型调用失败：TLS 握手失败 |
| `TIMEOUT` | `SocketTimeoutException` | 模型调用超时：Ns |
| `HTTP` | 响应非 2xx | 模型返回 HTTP xxx |
| `PARSE` | 响应体非法或内容为空 | 模型返回内容为空 / 解析模型响应失败 |
| `UNKNOWN` | 未归类 | 保留原始异常类型名 |

旧构造器仍产出 `UNKNOWN`，向后兼容，调用方无需改动。

## 测试

| 测试类 | 新增覆盖 |
| --- | --- |
| `AiConfigServiceTest` | 首个配置自动默认、第二个不抢默认、删除默认后新增再自动默认、D6 超时断言、密钥是否可用标记 |
| `AiConfigApiTest` | 状态接口三级权限与字段类型、页面含告警区块、日志页三级权限与关键字 |
| `HttpLlmTransportTest` | `PARSE` 分类、连接失败可读描述、空消息兜底文案 |

`mvn clean test`：**642 项全部通过**（合并最新 main 后重跑）。

## 端到端验证

在 dev（H2）环境下，用临时 hosts 构造「双 A 记录、首个不可达」场景：

| 验证项 | 结果 |
| --- | --- |
| D1 多地址回退 | 连通性测试 `success=true`，耗时 5046ms（等满首个地址 5s 后回退成功） |
| D2 状态接口 | `{"keySecretConfigured":true}`；未配置时页面显示常驻告警 |
| D3 首个配置 | 新增第一条返回 `isDefault:1`，第二条 `isDefault:0` |
| D4 日志页 | 游客 302 跳登录、普通用户 403、管理员 200；触发推荐后日志接口可查 `FALLBACK` 记录 |
| D5 失败分类 | 坏域名返回「DNS 解析失败」，服务端日志 `kind=DNS` |
| D6 超时 | 配置 `timeoutSeconds=100` 时，连通性测试 5.02s 返回「模型调用超时：5s」 |

## 尚未完成

| 项 | 说明 |
| --- | --- |
| 真实 DeepSeek 多 IP 回归 | 本次用模拟双 A 记录验证机制，真实 CDN 环境需测试人员复测 |
| D4 页面手工走查 | 自动化覆盖了权限与接口，浏览器交互未人工走查 |
| 失败分类的统计聚合 | 目前 `FailureKind` 只用于日志与提示，未落库；如后续要在仪表盘分桶统计需加字段 |

## 对后续任务的影响

| 任务 | 说明 |
| --- | --- |
| 组员拉取依赖 | `pom.xml` 新增 okhttp，需重新同步 Maven 依赖 |
| 后续 AI 排查 | 优先看 `/admin/ai-logs`，结合服务端日志的 `kind=` 定位 |
| 预置方案/其他模块 | 不受影响，传输层接口 `LlmTransport` 未变 |

## 修订记录

| 版本 | 日期 | 内容 |
| --- | --- | --- |
| v1.0 | 2026-12-23 | D1～D6 逐项修复；传输层换 OkHttp、新增状态接口与日志页、失败分类、测试超时收敛；补测试与端到端验证 |
