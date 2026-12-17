# P03 后台报价管理与 CSV 导入 计划书

> 版本：v1.0｜日期：2026-12-17
> 需求依据：[需求规格说明书](../需求/需求规格说明书.md) FR-AD-05、FR-HW-05，验收第 2 条「导入一批 CSV 报价 → 逐行校验、脏行跳过并报告」
> 任务编号：P03｜负责人：乙包
> 前置：P01 已合并（#38，报价快照与 6 小时时效）、甲 U03 已合并（#15，管理员拦截）、H05 已合并（#56，后台硬件管理）
> 状态：实施中（随代码同一 PR 提交）

## 1. 本任务要解决什么

P01 把「报价怎么存、过期怎么降级」定下来了，但写入口只有代码调用 `PriceService.recordSnapshot`。
数据采集同学拿到一批三平台价格后，没有页面可用：既不能单条补录，也不能把 CSV 一次性灌进来并知道哪些行脏了。
P03 补上这个入口，且导入结果的「成功 / 失败 / 第几行为什么失败」必须能直接看到（验收第 2 条）。

## 2. 范围

### 2.1 做什么

| 内容 | 说明 |
| --- | --- |
| 单条录入 | `POST /admin/api/prices`，平台、价格、店铺、链接、采集时间 |
| 按型号查看 | `GET /admin/api/prices?hardwareId=`，返回该型号全部报价快照（含历史），标出是否过期 |
| CSV 导入 | `POST /admin/api/prices/import`（multipart），逐行校验，脏行跳过并汇总报错 |
| 管理页面 | `/admin/price`：选型号、单条录入、报价历史、CSV 导入与结果 |

### 2.2 不做什么

| 不做 | 归属 |
| --- | --- |
| 报价采集爬虫 | 不在需求内，数据靠人工 / 外部脚本产出 CSV |
| 价格趋势曲线 | P05 |
| 修改或删除历史快照 | 快照只追加不覆盖（P01 口径），本任务同样不提供 |
| 硬件型号增删改 | H05 |
| 导入批次表与回滚 | 需求只要求逐行校验与汇总报错；失败行不落库即等价于跳过 |

## 3. 设计决策

### 3.1 写入口复用 P01，不另写插入逻辑

单条录入与 CSV 每条成功行都调用 `PriceService.recordSnapshot(...)`：
平台枚举、价格 > 0、硬件存在性、6 小时有效期计算全部由 P01 负责。
本任务只做「输入整形与逐行校验」，避免出现第二套报价口径。

### 3.2 CSV 以 hardwareId 定位型号

表头固定六列：

```csv
hardwareId,platform,price,shop,url,fetchedAt
1,JD,1999.00,京东自营,https://item.jd.com/1.html,2026-12-17 10:00:00
```

| 列 | 必填 | 规则 |
| --- | --- | --- |
| `hardwareId` | 是 | 正整数，且型号必须存在 |
| `platform` | 是 | JD / TAOBAO / PDD，忽略大小写 |
| `price` | 是 | 大于 0，保留两位小数，上限 99999999.99（与 DECIMAL(10,2) 对齐） |
| `shop` | 否 | ≤120 字 |
| `url` | 否 | ≤500 字 |
| `fetchedAt` | 否 | `yyyy-MM-dd HH:mm:ss` 或 ISO；留空取当前时间；不允许晚于当前时间 |

选择 `hardwareId` 而不是「品牌 + 型号」：型号名称里常带空格与特殊符号，按名称匹配容易误配；
后台页面已经能看到 ID，采集表由本组维护，用 ID 最稳。

### 3.3 逐行校验、脏行跳过

- 表头不正确、文件为空、引号未闭合 → 整份拒绝（400），因为无法可靠定位后续行
- 数据行逐行校验，失败行不落库，记 `行号 + 原因 + 原文`，继续处理下一行
- 返回 `{total, success, failed, errors[]}`；`errors[].line` 是 CSV 物理行号（表头为第 1 行），方便直接打开文件定位
- 汇总写 `log.info`，满足 NFR-08「导入结果有日志」

CSV 解析用自实现的小型状态机：支持双引号包裹、字段内逗号、`""` 转义与 CRLF，去除 UTF-8 BOM。
不引第三方 CSV 库——格式固定六列，规则简单，多一个依赖不划算。

### 3.4 采集时间容错

页面 `datetime-local` 提交 `2026-12-17T10:00`，CSV 常见写法是 `2026-12-17 10:00:00`。
两种都接受；晚于当前时间判为脏行（采集时间不可能在未来），时区按服务器本地时间，与 P01 现有 `LocalDateTime.now()` 口径一致。

### 3.5 历史快照全量展示

`GET /admin/api/prices?hardwareId=` 返回该型号全部快照，按采集时间倒序、ID 倒序。
页面每行标「现价 / 已过期」，让管理员在补录前能看出上一次是什么时候采的，避免重复灌同一天的旧数据。

## 4. 接口

统一 `ApiResponse`；管理员会话，游客 401、普通用户 403。

### 4.1 单条录入

`POST /admin/api/prices`

```json
{
  "hardwareId": 12,
  "platform": "JD",
  "price": 2899.00,
  "shop": "七彩虹京东官方旗舰店",
  "url": "https://item.jd.com/100000000001.html",
  "fetchedAt": "2026-12-17T10:00"
}
```

返回 `PriceRecordView`：`id / hardwareId / platform / price / shop / url / fetchedAt / expiresAt / expired`。
型号不存在 404；平台、价格、时间非法 400。

### 4.2 按型号查看

`GET /admin/api/prices?hardwareId=12` → `List<PriceRecordView>`，全部快照，新的在前；型号不存在 404。

### 4.3 CSV 导入

`POST /admin/api/prices/import`，`multipart/form-data`，字段名 `file`。

```json
{
  "total": 3,
  "success": 2,
  "failed": 1,
  "errors": [
    {"line": 4, "reason": "price 必须大于 0", "raw": "1,PDD,-5,拼多多店,,"}
  ]
}
```

文件为空 / 表头不正确 / 引号未闭合 → 400；其余情况 200 + 逐行结果。

## 5. 改动文件

| 文件 | 改动 |
| --- | --- |
| `service/price/PriceAdminService.java` | 新增：单条录入、按型号历史、CSV 解析与逐行导入 |
| `service/price/dto/PriceRecordRequest.java` | 新增：录入请求体 |
| `service/price/dto/PriceRecordView.java` | 新增：快照视图（含过期标记） |
| `service/price/dto/PriceImportResult.java` | 新增：导入汇总 |
| `service/price/dto/PriceImportError.java` | 新增：脏行明细 |
| `web/admin/PriceAdminApi.java` | 新增管理接口 |
| `web/admin/AdminPageController.java` | 新增 `/admin/price` 页面入口 |
| `templates/admin/price.html` | 新增管理页面 |
| `static/js/admin-price.js` | 新增页面交互 |
| `templates/fragments/nav.html` | 管理员导航加「报价管理」 |
| 测试 | `PriceAdminApiTest` |
| `docs/项目进度.md` | P03 终态（同一 PR） |

## 6. 测试方案

真实连库（H2 + Flyway），`@Transactional` 回滚。

| # | 场景 | 预期 |
| --- | --- | --- |
| 1 | 游客 / 普通用户访问 | 401 / 403 |
| 2 | 单条录入型号 4 的京东价 | 200；`/admin/api/prices` 可查到；`/api/hardware/4/prices` 京东为 `FRESH` 且价格一致 |
| 3 | 录入不存在的型号 | 404 |
| 4 | 平台非法 / 价格 0 / 采集时间在未来 | 400 |
| 5 | 查看不存在型号的历史 | 404 |
| 6 | 混合 CSV（2 行合法、1 行负价） | `total=3 success=2 failed=1`；错误行号 4；历史新增 2 条 |
| 7 | 表头不正确 | 400 |
| 8 | 空文件 / 只有表头 | 400 |
| 9 | 列数不足的行 | 计入失败行，原因含「列数」 |
| 10 | 未知型号 / 非法平台的行 | 计入失败行，不影响其余行 |
| 11 | 页面 `/admin/price` | 管理员 200，含「报价管理」；游客跳登录 |

## 7. 完成标志

- [ ] 单条录入后前台 `/api/hardware/{id}/prices` 立即为 `FRESH`
- [ ] CSV 逐行校验、脏行跳过、错误行号可直接定位
- [ ] 表头 / 空文件 / 格式错误整份拒绝
- [ ] 页面可选型号、录价、看历史、导入并显示结果
- [ ] `mvn test` 全绿
- [ ] 进度表同步 P03 终态
