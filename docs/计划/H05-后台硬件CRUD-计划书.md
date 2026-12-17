# H05 后台硬件 CRUD 计划书

> 版本：v1.0｜日期：2026-12-17
> 需求依据：[需求规格说明书](../需求/需求规格说明书.md) FR-AD-03，FR-AD-01
> 字段口径：[ZjGuide 硬件字段字典](../需求/ZjGuide硬件字段字典.md) §2 固定列、§3 兼容字段
> 任务编号：H05｜负责人：乙包
> 前置：H01 已合并（#26，字段字典与 28 条样本）、甲 U03 已合并（#15，管理员拦截）
> 状态：实施中（随代码同一 PR 提交）

## 1. 本任务要解决什么

样本入库之后，型号仍只能靠改 SQL 迁移维护。H05 给管理员一个页面，把「加一个型号、改参数、下架、删除」变成填表，
并且把字段字典的口径（哪九类、兼容标签必填哪些键）落成保存前的校验，避免脏数据进库再靠前台页面兜底。

## 2. 范围

### 2.1 做什么

| 内容 | 说明 |
| --- | --- |
| 型号列表 | `GET /admin/api/hardware`，含下架型号，支持类目 / 状态 / 关键字过滤 |
| 型号详情 | `GET /admin/api/hardware/{id}`，供编辑表单回填原始 JSON |
| 新增 | `POST /admin/api/hardware`，保存前做固定列、JSON 语法、必填键校验 |
| 编辑 | `PUT /admin/api/hardware/{id}`，同样校验；改完前台列表 / 详情即时生效 |
| 上下架 | `PUT /admin/api/hardware/{id}/status`，0 下架 / 1 上架 |
| 删除 | `DELETE /admin/api/hardware/{id}`，仅无引用时物理删除，否则提示改下架 |
| 管理页面 | `/admin/hardware`，列表 + 新增 / 编辑弹层 |

### 2.2 不做什么

| 不做 | 归属 |
| --- | --- |
| 别名增删与归一化冲突检测 | FR-AD-04，H03 |
| 报价录入、CSV 批量导入 | P03 |
| 批量上架 / 批量删除 | 无需求，不做 |
| 操作审计日志 | 需求未要求；现有日志只记 AI 调用 |
| 枚举值越界校验（如 `formFactor` 只允许 ATX/MATX/ITX） | 字段字典允许值由采集端保证；本任务只校验 JSON 语法与必填键，避免把尚在扩充的枚举写死在后台 |

## 3. 设计决策

### 3.1 权限沿用 AdminInterceptor，不新增鉴权代码

路径以 `/admin/api/` 与 `/admin/` 开头，由既有拦截器统一处理：游客 401 / 跳登录、普通用户 403、管理员放行（FR-AD-01）。
接口与页面都不做「仅隐藏按钮」式防护，权限在服务端强制（NFR-03）。

### 3.2 「必填键」按字段字典 §3 的兼容字段表

`params` 是展示字段，字典 §4 明确写的是「建议键」，缺失时详情页显示「未知」（H04 已实现）。
因此本任务对 `params` 只校验「是合法 JSON 对象」，缺失键不阻断保存；真正的必填键校验落在 `compat_tags`：

| 类目 | 必填键 |
| --- | --- |
| CPU | `socket`、`tdp` |
| MOTHERBOARD | `socket`、`memoryType`、`formFactor`、`m2Slots` |
| RAM | `memoryType`、`capacityGb` |
| GPU | `lengthMm`、`tdp`、`powerConnector8pinCount` |
| SSD | `interface` |
| PSU | `wattage`、`pcie8pinCount` |
| CASE | `supportedFormFactors`、`maxGpuLengthMm`、`maxCoolerHeightMm` |
| COOLER | `supportedSockets`、`heightMm` |
| MONITOR | `resolution` |

必填键存在性之外校验类型：`supportedFormFactors` / `supportedSockets` 必须是非空数组，其余必须是非空标量（文本或数字）。
理由：兼容引擎按数组遍历机箱板型与散热插槽，存成字符串会让规则静默变成「无法判断」，属于必须挡在保存前的错误。

必填表放在 `HardwareFieldDictionary.requiredCompatKeys(category)`，与参数中文名、单位同源，避免后台校验和详情页展示各写一份。

### 3.3 固定列校验

| 字段 | 规则 |
| --- | --- |
| `category` | 必填，九类之一（忽略大小写，存大写） |
| `brand` | 必填，去首尾空白后 1~50 字 |
| `model` | 必填，去首尾空白后 1~120 字；`(brand, model)` 唯一 |
| `perfScore` | 必填，0~100 整数（字典 §2） |
| `refPrice` | 可空；有值时必须大于 0，不允许填 0（字典 §2） |
| `status` | 可空，默认 1；只允许 0 / 1 |
| `params` / `compatTags` | 空白 → `params` 存 null；`compatTags` 必填且必须是合法 JSON 对象 |

`(brand, model)` 重复在服务层先查再报 `BAD_REQUEST`，给管理员可读提示，不把数据库唯一键异常直接抛到页面。

### 3.4 删除与下架分开

- 下架（`status=0`）：随时可用。列表不再显示，详情页仍可打开（H04 已定义语义）。
- 删除：物理删除，但 `price` / `build_item` / `hardware_alias` 有外键引用，先数三张表；有引用则返回 400
  「已有报价/方案/别名引用，请改为下架」，不做级联删除、不静默改状态。

### 3.5 编辑用 LambdaUpdateWrapper，支持把字段清空

MyBatis-Plus `updateById` 默认忽略 null 字段，编辑时把 `params` 或 `refPrice` 清空会不生效。
因此更新与上下架统一走 `LambdaUpdateWrapper.set(...)`，并显式写 `updated_at`（H2 没有 `ON UPDATE`，显式写保证测试环境与 MySQL 一致）。

### 3.6 前台即时生效无需缓存失效

前台列表 / 详情每次请求都从 `hardware` 表读并现算价格（H02/H04 无本地缓存），所以保存成功即生效。
测试用「改 GPU 12 参考价 → `/api/hardware/12` 的 `lowestPrice` 变化」证明这条链路。

## 4. 接口

统一 `ApiResponse`，管理员会话；游客 401，普通用户 403。

### 4.1 列表

`GET /admin/api/hardware?category=&status=&keyword=`

过滤参数均可空：`category` 九类，`status` 0/1，`keyword` 匹配品牌或型号（包含、忽略大小写）。
按 ID 倒序（新建的排前面），不分页：型号目标规模约 102 条，后台一次列全便于检索。

```json
{"code":0,"message":"ok","data":[
  {"id":28,"category":"MONITOR","categoryLabel":"显示器","brand":"AOC","model":"Q27G3XMN",
   "params":"{\"panel\":\"VA\"}","compatTags":"{\"resolution\":\"2K\"}",
   "perfScore":66,"refPrice":null,"status":1,"updatedAt":"2026-12-09T10:00:00"}
]}
```

### 4.2 详情 / 新增 / 编辑 / 上下架 / 删除

| 方法 | 路径 | 请求体 | 说明 |
| --- | --- | --- | --- |
| GET | `/admin/api/hardware/{id}` | — | 不存在 404 |
| POST | `/admin/api/hardware` | 见下 | 返回落库后的视图 |
| PUT | `/admin/api/hardware/{id}` | 同 POST | 全量覆盖，不存在 404 |
| PUT | `/admin/api/hardware/{id}/status` | `{"status":0}` | 只改状态 |
| DELETE | `/admin/api/hardware/{id}` | — | 有引用 400，不存在 404 |

```json
{
  "category": "GPU",
  "brand": "Colorful",
  "model": "战斧 GeForce RTX 5060 DUO 8GB",
  "params": "{\"vramGb\":8,\"gpuChip\":\"RTX 5060\"}",
  "compatTags": "{\"lengthMm\":231,\"tdp\":145,\"powerConnector8pinCount\":1}",
  "perfScore": 60,
  "refPrice": 2949.00,
  "status": 1
}
```

## 5. 改动文件

| 文件 | 改动 |
| --- | --- |
| `service/hardware/HardwareFieldDictionary.java` | 新增九类必填兼容键表与「数组键」判定 |
| `service/hardware/HardwareAdminService.java` | 新增：列表 / 详情 / 新增 / 编辑 / 上下架 / 删除与全部校验 |
| `service/hardware/dto/HardwareAdminView.java` | 新增：后台视图（含原始 JSON） |
| `service/hardware/dto/HardwareUpsertRequest.java` | 新增：新增 / 编辑请求体 |
| `web/admin/HardwareAdminApi.java` | 新增管理接口 |
| `web/admin/AdminPageController.java` | 新增 `/admin/hardware` 页面入口 |
| `templates/admin/hardware.html` | 新增管理页面 |
| `static/js/admin-hardware.js` | 新增页面交互 |
| `templates/fragments/nav.html` | 管理员导航加「硬件库」 |
| 测试 | `HardwareAdminApiTest` |
| `docs/项目进度.md` | H05 终态（同一 PR） |

## 6. 测试方案

真实连库（H2 + Flyway），`@Transactional` 回滚。

| # | 场景 | 预期 |
| --- | --- | --- |
| 1 | 游客 / 普通用户访问管理接口 | 401 / 403 |
| 2 | 管理员列表无过滤 | 28 条，含完整 JSON 字段 |
| 3 | 新增（在售） | 200 并返回 ID；`/api/hardware/{id}` 200；前台按类目列表可查到 |
| 4 | 新增（下架） | 前台列表不出现；详情 200 且 `status=0` |
| 5 | `params` 非法 JSON | 400 |
| 6 | `compatTags` 非法 JSON / 非对象 | 400 |
| 7 | 缺必填兼容键（GPU 缺 `tdp`） | 400，提示缺 `tdp` |
| 8 | 数组键存成字符串（CASE `supportedFormFactors`） | 400 |
| 9 | `(brand, model)` 重复 | 400 |
| 10 | `perfScore` 缺失 / 越界 101 | 400 |
| 11 | `refPrice=0` | 400 |
| 12 | 未知类目 / 状态非 0-1 | 400 |
| 13 | 编辑 GPU 12 参考价 | 200；`/api/hardware/12` 的 `lowestPrice` 立即变为新参考价 |
| 14 | 编辑不存在 ID | 404 |
| 15 | 下架 GPU 12 | 前台列表不再返回；`/api/hardware/12` 仍 200 |
| 16 | 删除有报价的 GPU 12 | 400，提示改下架 |
| 17 | 删除新建型号 | 200；`/api/hardware/{id}` 404 |
| 18 | 页面 `/admin/hardware` | 管理员 200，含「硬件库」标题；游客 302 到登录页 |

## 7. 完成标志

- [ ] 管理接口五个动作全部可用，权限走 AdminInterceptor
- [ ] JSON 语法与九类必填兼容键在保存前拦截，错误信息指出具体键
- [ ] 新增 / 编辑 / 上下架 / 删除后前台列表与详情行为符合预期
- [ ] 有引用时拒绝删除并提示下架
- [ ] `mvn test` 全绿
- [ ] 进度表同步 H05 终态
