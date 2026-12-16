# A06 AI 配置后台 变更记录

> 需求依据：[需求规格说明书](../需求/需求规格说明书.md) FR-AD-08、FR-AD-01、NFR-03
> 计划文档：[A06-AI配置后台-计划书.md](../计划/A06-AI配置后台-计划书.md)
> 完成日期：2026-12-16｜负责人：甲包

## 交付内容

| 模块 | 文件 | 作用 |
| --- | --- | --- |
| 配置服务 | `service/ai/AiConfigService` | 列表、新增、编辑、删除、设默认、连通性测试；密钥加密与脱敏 |
| DTO | `service/ai/dto/AiConfigView`、`AiConfigSaveRequest`、`AiConfigTestResult` | 脱敏视图、保存入参、测试结果 |
| Mapper | `domain/mapper/AiConfigDefaultMapper` | 事务内清除其他默认标记 |
| 管理接口 | `web/admin/AiConfigApi` | `/admin/api/ai-configs` 增删改查、设默认、测试 |
| 页面入口 | `web/admin/AdminPageController` | `/admin` 重定向到 `/admin/ai-config`，真实控制器返回页面 |
| 页面 | `templates/admin/ai-config.html`、`static/js/admin-ai-config.js` | 列表、新增/编辑弹窗、设默认、测试、删除 |

## 实现要点

### 1. 密钥只存密文，只展示脱敏值

- 新增时 `apiKey` 必填，通过 `ApiKeyCipher.encrypt()` 加密后写入 `api_key_cipher`；
- 编辑时 `apiKey` 留空沿用原密文，填写则重新加密；`clearKey=true` 时用 `LambdaUpdateWrapper` 显式把 `api_key_cipher` 置 NULL；
- `apiKey` 与 `clearKey` 同时提供返回 400；
- 列表视图 `AiConfigView` 不含 `apiKeyCipher` 与明文，只含 `maskedKey`（长度 ≤ 8 显示 `****`，否则前 3 + `****` + 后 4）与 `keyUsable`；
- 密钥不可解密时 `maskedKey` 为 `****`、`keyUsable=false`，页面提示重新填写；
- 无 `AI_KEY_SECRET` 时加密返回 400 业务错误，不写入半截记录。

### 2. 默认配置

`setDefault` 在事务内先 `clearDefaultExcept(id)` 清除其他 `is_default=1`，再设置目标为 1；正常操作路径下全表只有一条默认。删除默认配置后无默认记录，推荐自动走规则解析并标记 fallback。

### 3. 连通性测试

读取已保存配置并解密密钥，通过 `LlmTransport.chat()` 发起最小请求（系统提示“只回复 OK”，用户提示“连通性测试”），使用配置的 baseUrl、model、温度与超时；返回 `success`、`latencyMs`、`model`、安全 `message`，不写入 `ai_call_log`，不记录明文 key。

### 4. 后台页面

Bootstrap 5 页面复用公共导航栏；空列表显示“尚未配置供应商，AI 将使用规则解析”；操作按钮覆盖设为默认、测试连接、编辑、删除；所有服务端文本用 `textContent` 渲染；401 跳登录、403/400/5xx 均有提示。

## 测试

| 测试类 | 覆盖 |
| --- | --- |
| AiConfigServiceTest | 加密入库与脱敏、列表、编辑不改/重填/清空密钥、清空与填写互斥、默认唯一、删除、参数校验、连通性测试成功/失败/无密钥 |
| AiConfigApiTest | 游客 401/跳登录、普通用户 403、管理员页面与 `/admin` 重定向、列表不含密钥字段、非法参数 400、设默认仅一条默认、删除 |
| AdminInterceptorTest | 更新管理员访问 `/admin` 的重定向断言 |

`mvn clean package`：292 个测试全部通过。

## 尚未完成

| 项 | 归属 |
| --- | --- |
| 真实供应商连通性测试（需真实 API Key 与网络） | 联调 |
| 通用后台首页 / 仪表盘 | 乙 X01 |
| 提示词版本管理 | A07 |

## 修订记录

| 版本 | 日期 | 内容 |
| --- | --- | --- |
| v1.0 | 2026-12-16 | 配置 CRUD、密钥加密与脱敏、默认唯一、连通性测试、后台页面与测试 |
