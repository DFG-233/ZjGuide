# A06 AI 配置后台 计划书

> 版本：v1.0｜日期：2026-12-16
> 需求依据：[需求规格说明书](../需求/需求规格说明书.md) FR-AD-08、FR-AD-01、FR-AI-08、NFR-03
> 任务编号：A06｜负责人：甲包
> 前置：U03 已合并（PR #15）、A02 已合并（PR #23）、A03 已合并（PR #35）、A05 已合并（PR #39）
> 状态：实施完成（随代码同一 PR 提交）

## 1. 范围

### 1.1 本任务做什么

| 内容 | 需求来源 |
| --- | --- |
| 后台 AI 配置页面与列表，展示供应商、地址、模型、温度、超时、是否默认、密钥脱敏值 | FR-AD-08 |
| 新增/编辑/删除供应商配置，密钥用 `ApiKeyCipher.encrypt()` 加密入库 | FR-AD-08、NFR-03 |
| 设默认供应商，事务内保证任意时刻最多一条 `is_default=1` | FR-AD-08 |
| 连通性测试：用已保存配置向模型发起一次最小请求，返回成功/失败、耗时、错误原因 | FR-AD-08 |
| 页面与接口只回显脱敏密钥，任何响应、日志不出现明文 Key | FR-AD-08、NFR-03 |

### 1.2 本任务不做什么

| 不做 | 归属 |
| --- | --- |
| AI 推荐业务调用与降级解析（只消费 `ai_config`） | A02、A03 |
| 调用日志查询与统计 | A05 |
| 提示词版本管理 | A07 |
| 仪表盘汇总页面 | 乙 X01 |
| 多租户/按用户隔离的供应商配置 | 无此需求 |
| 数据库结构变更 | `ai_config` 现有字段已满足，见 2.1 |

**边界说明**：A02 只读默认配置（`is_default=1`），A06 只写配置；修改配置后下一次 `POST /api/ai/recommend` 即生效，不要求重启。

## 2. 设计决策

### 2.1 复用现有表结构，不做迁移

`ai_config` 现有列：`id`、`provider_name`、`base_url`、`model`、`api_key_cipher`、`temperature`、`timeout_seconds`、`is_default`，已覆盖 FR-AD-08 全部字段，**不新增 Flyway 迁移**。
默认标记沿用 `is_default`（1 默认 / 0 非默认），与 `LlmParser.loadDefaultConfig()` 的查询口径一致。

### 2.2 页面与接口范围

当前仓库没有 `/admin` 首页控制器与后台模板，A06 新增最小可用后台入口，只负责 AI 配置管理，不扩张为通用后台首页：

| 路径 | 方法 | 说明 |
| --- | --- | --- |
| `/admin/ai-config` | GET | 后台 AI 配置管理页（真实 `@Controller` 返回 `admin/ai-config`，不用 `addViewController`） |
| `/admin/api/ai-configs` | GET | 配置列表（不含密文与明文密钥，只含脱敏值） |
| `/admin/api/ai-configs` | POST | 新增配置 |
| `/admin/api/ai-configs/{id}` | PUT | 编辑配置（密钥留空表示不修改） |
| `/admin/api/ai-configs/{id}` | DELETE | 删除配置 |
| `/admin/api/ai-configs/{id}/default` | PUT | 设为默认 |
| `/admin/api/ai-configs/{id}/test` | POST | 连通性测试 |

以上接口均在 `/admin/**` 下，由 `AdminInterceptor` 统一保护：游客 401、普通用户 403、管理员放行（接口返回 401/403 JSON，页面游客跳登录、普通用户 403）。Controller 不重复写身份判断。

### 2.3 密钥处理规则

| 场景 | 行为 |
| --- | --- |
| 查询列表/详情 | `apiKeyCipher` 永不出现在返回 DTO；只返回 `maskedKey`，如 `sk-****abcd` |
| 新增配置 | 必填明文 key；服务端 `ApiKeyCipher.encrypt()` 后写入 `api_key_cipher` |
| 编辑配置 | key 字段留空/空白表示沿用原密文；填写则重新加密覆盖 |
| 清空密钥 | 显式 `clearKey=true` 才将 `api_key_cipher` 置空（用于验证降级等场景）；与填写明文 key 互斥，同时出现返回 400 |
| 删除配置 | 物理删除；删除的是默认配置后无默认记录，推荐自动走规则解析并标记 fallback（沿用 A03） |
| 脱敏规则 | 明文长度 ≤ 8 时只显示 `****`；否则保留前 3 与后 4 位，中间 `****`。脱敏基于解密后的明文在服务端计算，密文不参与展示 |
| 密钥不可解密 | `AI_KEY_SECRET` 未配置或密文损坏时，列表仍可展示，`maskedKey` 返回 `****`，页面提示“密钥不可解密，请重新填写”；保存/测试返回明确的业务错误 |

安全约束：
- 明文 key 只在新增/编辑请求体中出现，服务端不写入日志、不放入异常消息；
- 接口响应、页面 HTML 不包含 `api_key_cipher` 字段；
- `ApiKeyCipher` 未配置 `AI_KEY_SECRET` 时新增/编辑带 key、连通性测试返回 400 级业务错误（提示配置 `AI_KEY_SECRET`），不影响无密钥的规则解析演示；
- 仍复用 `GlobalExceptionHandler` 的统一 `{code,message,data}` 结构。

### 2.4 默认供应商与并发/事务

`setDefault(id)` 在 `@Transactional` 中执行：

1. 确认目标配置存在；
2. `UPDATE ai_config SET is_default = 0 WHERE is_default = 1 AND id <> ?`；
3. `UPDATE ai_config SET is_default = 1 WHERE id = ?`。

`ai_config` 表没有 `is_default` 唯一约束；并发下可能短暂出现两条默认，`LlmParser.loadDefaultConfig()` 使用 `limit 1` 兜底。计划不做数据库唯一索引迁移，避免扩大范围；如需强约束，评审时再决定新增迁移。

新增配置时 `isDefault` 默认为 0；新增并设为默认在同一次请求内完成（可选，或只允许通过 `/default` 设置，二选一，建议统一走 `/default` 以保持接口简单）。

### 2.5 字段校验

| 字段 | 规则 |
| --- | --- |
| `providerName` | 必填，去除首尾空白后 1~50 字符 |
| `baseUrl` | 必填，合法 `http://` 或 `https://` 绝对地址，长度 ≤ 300，去除首尾空白与尾部 `/` |
| `model` | 必填，去除首尾空白后 1~100 字符 |
| `apiKey` | 新增必填；编辑可空；长度 ≤ 500，禁止纯空白 |
| `temperature` | 可选，默认 0.30，范围 0~2，最多 2 位小数 |
| `timeoutSeconds` | 可选，默认 20，范围 1~120 的整数 |
| `clearKey` | 可选布尔；与 `apiKey` 同时提供返回 400 |

非法输入抛 `BusinessException(ErrorCode.BAD_REQUEST, ...)`，由全局异常处理返回 400；错误消息不包含密钥原文。

### 2.6 连通性测试

`POST /admin/api/ai-configs/{id}/test`：

1. 读取配置，若未保存密钥或密钥不可解密返回失败的测试结果（或 400 业务错误，建议返回 `ApiResponse.ok(TestResult.fail(...))`，让后台页面直接展示原因，不打断管理流程）；
2. 用配置解密得到明文 key，通过 `LlmTransport.chat()` 发起最小请求：系统提示词“只回复 OK”，用户提示词“连通性测试”，使用该配置的 base_url、model、温度、超时；
3. 返回 `TestResult`：`success`、`latencyMs`、`model`、`message`（成功为“连接成功”，失败为异常类型/状态码的安全描述，不含 key 与响应体全文）；
4. 不写入 `ai_call_log`（这不是用户推荐请求，无 userId 绑定；如需要可观测只写应用日志，脱敏级别）；
5. 测试调用复用 `LlmTransport` 接口，测试中注入假实现，避免真实网络。

测试入口放在 `service/ai/AiConfigService` 或独立 `AiConfigTestService`，不把管理逻辑塞进 `LlmParser`。

### 2.7 页面

新增模板 `templates/admin/ai-config.html` 与脚本 `static/js/admin-ai-config.js`，使用公共导航栏片段（`fragments/nav :: navbar`），与技术栈现有 Bootstrap 5 一致：

- 列表：供应商、Base URL、模型、温度、超时、默认标记、密钥脱敏值、操作（设为默认/编辑/测试/删除）；空列表显示空态提示“尚未配置供应商，AI 将使用规则解析”；
- 表单：新增/编辑弹窗或内联表单；编辑时密钥输入框留空表示不修改，旁边提示当前脱敏值；
- 操作反馈：测试连接显示进行中/成功（耗时）/失败原因；保存/删除/设默认后刷新列表；
- 错误提示覆盖 401（跳登录）、403（无权限）、400（参数错误）、5xx/网络错误；
- 所有未受信任文本用 `textContent` 渲染，避免 XSS。

## 3. 改动文件

| 类型 | 文件 | 改动 |
| --- | --- | --- |
| 新增 | `service/ai/dto/AiConfigView.java` | 脱敏后的配置视图（含 maskedKey，不含密文） |
| 新增 | `service/ai/dto/AiConfigSaveRequest.java` | 新增/编辑入参（apiKey、clearKey 等） |
| 新增 | `service/ai/dto/AiConfigTestResult.java` | 连通性测试结果 |
| 新增 | `service/ai/AiConfigService.java` | 列表、新增、编辑、删除、设默认、测试；加解密与校验 |
| 修改 | `domain/mapper/AiConfigMapper.java` | 清空其他默认标记的更新方法（注解 SQL） |
| 新增 | `web/admin/AiConfigApi.java` | `/admin/api/ai-configs` 接口 |
| 新增 | `web/admin/AdminController.java`（或并入 `AiConfigPageController`） | `GET /admin/ai-config` 返回页面 |
| 新增 | `resources/templates/admin/ai-config.html` | 后台 AI 配置页面 |
| 新增 | `resources/static/js/admin-ai-config.js` | 页面交互 |
| 修改/新增 | 测试（见第 4 节） | 服务层、接口层、页面权限测试 |

## 4. 测试方案

### 4.1 服务层（`AiConfigServiceTest`，使用测试密钥构造 `ApiKeyCipher`）

| 场景 | 预期 |
| --- | --- |
| 新增配置 | 入库成功，`api_key_cipher` 为密文且不等于明文，列表返回 `maskedKey` |
| 列表 | 不包含 `api_key_cipher` 字段；`isDefault`、温度、超时为预期值 |
| 编辑不改密钥（apiKey 留空） | 原密文保持可解密，配置其他字段更新 |
| 编辑重新填 key | 密文变化且可解密为新 key |
| 编辑 `clearKey=true` | 密文置空，列表 maskedKey 为空 |
| 同传 apiKey 与 clearKey | 抛 `BusinessException`（400） |
| 设默认 | 原默认变 0，目标变 1，全表只有一个 `is_default=1` |
| 删除配置 | 记录消失；删除默认后无默认配置 |
| 非法 baseUrl、温度越界、超时越界、空模型/供应商 | 抛 `BusinessException`（400） |
| `AI_KEY_SECRET` 未配置时新增带 key | 抛业务错误（提示无法加密），不写入半截记录 |

### 4.2 连通性测试（`AiConfigServiceTest`）

| 场景 | 预期 |
| --- | --- |
| 假 transport 返回成功 | `success=true`，latencyMs ≥ 0，message=连接成功，调用参数使用配置的 model/baseUrl/超时/温度 |
| 假 transport 抛 `LlmException(401)` | `success=false`，message 含“HTTP 401”，不含明文 key |
| 无密钥/密钥不可解密 | `success=false`，不调用 transport，提示密钥不可用 |

### 4.3 接口与页面（`AiConfigApiTest`）

| 场景 | 预期 |
| --- | --- |
| 游客访问 `/admin/api/ai-configs` 或 `/admin/ai-config` | 接口 401，页面重定向登录页 |
| 普通用户访问 | 接口 403，页面 403 |
| 管理员访问列表/新增/编辑/设默认/删除/测试 | 200，返回 `{code:0,data}`；响应体不出现明文 key 与密文字段 |
| 管理员页面 | 200，模板为 `admin/ai-config`，含空态或配置列表 |
| 非法参数 | 400 `{code:400}` |
| 测试接口使用假 transport | 返回 `success` 与 `latencyMs` |

### 4.4 回归

- 通过后台新增并设为默认后，`LlmParser` 能读默认配置（不连真实网络时只验证读取路径或使用假 transport）；
- 无默认配置时 `AiRecommendationService` 仍走规则解析并标记 `fallback=true`（A03 测试）；
- `mvn clean package` 全量通过。

## 5. 风险与待确认

| # | 问题 | 建议 | 影响 |
| --- | --- | --- | --- |
| 1 | 当前没有 `/admin` 首页，只新增 `/admin/ai-config` 会不会让导航“管理后台”落 404 | 计划只做 `/admin/ai-config`；如有需要，可同时把 `/admin` 重定向到 `/admin/ai-config`（最小改动） | 需评审确认是否做重定向 |
| 2 | 并发设默认可能短暂出现两条默认 | `LlmParser` 用 `limit 1` 兜底；如需严格约束再加唯一索引迁移 | 可接受 |
| 3 | 连通性测试是否写入 `ai_call_log` | 建议不写（无用户绑定，避免污染用户调用统计）；只返回测试结果 | 与 A05 口径对齐 |
| 4 | 是否允许删除默认配置 | 允许；删除后无默认记录，推荐走规则解析并提示降级 | 便于验收第 9 条 |
| 5 | 后台页面是否需要单独的样式/导航高亮 | 先复用现有 `app.css` 与公共导航 | 后续统一收口 |

## 6. 完成标志

- [ ] 后台 AI 配置页面可用，管理员可增删改配置、设默认、测试连接
- [ ] 密钥只以 AES-GCM 密文入库，页面和接口只返回脱敏值，日志与响应无明文 Key
- [ ] 任意时刻最多一条默认配置（正常操作路径），推荐按默认配置生效
- [ ] 游客 401、普通用户 403、管理员放行，页面与接口权限一致
- [ ] `mvn clean package` 通过，A02/A03/A05 既有测试与新增测试全绿
- [ ] 变更记录写入 `docs/变更记录/A06-AI配置后台.md`，进度表随 PR 更新

## 7. 修订记录

| 版本 | 日期 | 内容 |
| --- | --- | --- |
| v1.0 | 2026-12-16 | 初稿。配置 CRUD、密钥加密与脱敏、默认唯一、连通性测试、后台页面与测试方案 |
