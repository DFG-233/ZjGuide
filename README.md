# ZjGuide

攒机指南 —— 用一句自然语言说清预算和用途，得到能照着买的整机配置单。

> **当前阶段**：第一版（MVP）功能已全部交付——工程、账号权限、硬件库（102 型号/306 别名/19 报价）、九槽位攒机与实时计价、11 条兼容规则、方案保存分享、20 套预置方案（0 阻断、可浏览）、AI 导购与推荐、天梯图、方案广场、收藏、我的配置与后台管理、价格趋势（P05）、数据巡检（X03）均已合并，全项目 45 个任务清零；全量测试 642 项通过。演示材料见 [docs/团队/](docs/团队/)，冒烟脚本与验收走查按三条线分别归档。详见 [docs/项目进度.md](docs/项目进度.md)。
>
> 项目文档已全部收纳在 [docs/](docs/README.md)，克隆后即可查阅需求、分工、协作流程、计划与进度，不再依赖仓库外文件。

## 快速导航

| 文档 | 位置 | 说明 |
| --- | --- | --- |
| **项目进度** | [docs/项目进度.md](docs/项目进度.md) | 全部模块与完成状态，**每完成一个模块必须更新** |
| 文档规范 | [docs/README.md](docs/README.md) | 文档目录约定，所有组员遵守 |
| 任务分工 | [docs/团队/任务分类与三人分工建议.md](docs/团队/任务分类与三人分工建议.md) | 任务编号、难度、工作包 |
| 任务依赖 | [docs/团队/任务依赖与三条工作线.md](docs/团队/任务依赖与三条工作线.md) | 前置条件与阻塞关系 |
| 协作流程 | [docs/团队/GitHub协作与IDEA操作手册.md](docs/团队/GitHub协作与IDEA操作手册.md) | 分支、PR、审查、冲突处理 |
| 计划文档 | [docs/计划/](docs/计划/) | 每个任务开始前的实施计划 |
| 变更记录 | [docs/变更记录/](docs/变更记录/) | 已完成任务的说明 |
| 需求规格 | [docs/需求/需求规格说明书.md](docs/需求/需求规格说明书.md) | 功能编号 FR-xx 与验收标准 |

## 技术栈

| 层面 | 选型 |
| --- | --- |
| 语言 / 运行时 | Java 21 |
| 框架 | Spring Boot 3.3.13 |
| 持久层 | MyBatis-Plus 3.5.9（含 jsqlparser 分页插件） |
| 数据库 | MySQL 8.0；本地快速启动可用 H2 内存库 |
| 迁移 | Flyway |
| 密码加密 | spring-security-crypto（BCrypt，不启用 Security 过滤器链） |
| 视图 | Thymeleaf + Bootstrap 5 |
| 图表 | ECharts（天梯图 P04） |
| 测试 | JUnit 5 |

## 快速开始

### 方式一：不装数据库，直接跑（推荐第一次验证）

```bash
cd ZjGuide
mvn spring-boot:run
```

默认启用 `dev` profile，使用 H2 内存库并自动建表。打开 <http://localhost:8080>。

这种方式的数据重启即清空，只用于确认环境是否正常，**不能作为交付或演示数据**。

### 方式二：使用本机 MySQL（正式开发）

1. 建库建账号，把 `CHANGE_ME` 换成自己的密码后执行：

```bash
mysql -u root -p < db/init-local.sql
```

2. 启动时指定 profile 和密码：

```bash
# Windows Git Bash
DB_PASSWORD=你的密码 mvn spring-boot:run -Dspring-boot.run.profiles=mysql

# 或打包后运行
mvn clean package
DB_PASSWORD=你的密码 java -jar target/zjguide-0.1.0-SNAPSHOT.jar --spring.profiles.active=mysql
```

表结构由 Flyway 在首次启动时自动创建，不需要手工执行建表语句。

### 验证是否正常

```bash
curl http://localhost:8080/api/health
# 期望：{"code":0,"message":"ok","data":{"database":"UP",...}}
```

### 默认管理员账号

首次启动时 Flyway 迁移 V8 会自动创建一个初始管理员（已存在同名账号则跳过）：

| 用户名 | 初始密码 | 角色 |
| --- | --- | --- |
| `admin` | `Admin@123456` | `ADMIN` |

登录后请尽快到「我的 → 资料」修改密码；该默认口令仅用于本地开发与测试演示。

## 环境变量

复制 `.env.example` 参考，或用系统环境变量提供。**不要把真实密码提交进仓库。**

| 变量 | 说明 | 默认 |
| --- | --- | --- |
| `SERVER_PORT` | 服务端口 | 8080 |
| `DB_HOST` / `DB_PORT` | MySQL 地址 | localhost / 3306 |
| `DB_NAME` | 库名 | zjguide |
| `DB_USER` / `DB_PASSWORD` | 数据库账号 | zjguide / 空 |

## 目录结构

```
ZjGuide/
├── pom.xml
├── README.md                          本文件
├── db/init-local.sql                  建库建账号脚本（表结构由 Flyway 负责）
├── .env.example                       环境变量样例
├── .gitmessage                        提交信息模板（每人本地启用一次）
├── docs/                              项目文档（全部纳入仓库）
│   ├── README.md                      文档规范
│   ├── 项目进度.md                    模块与完成状态，必须持续更新
│   ├── 需求/                          需求规格说明书 v1.1 与备份
│   ├── 团队/                          分工、依赖、协作流程
│   ├── 计划/                          任务开始前的计划书
│   └── 变更记录/                      已完成任务的说明
├── .github/                           当前含 PR 模板
└── src/
    ├── main/java/com/zjguide/
    │   ├── ZjGuideApplication.java
    │   ├── common/                    统一响应、错误码、业务异常、全局异常、Session 常量
    │   ├── config/                    MyBatis-Plus、密码编码器、页面路由、启动自检
    │   ├── domain/
    │   │   ├── entity/                11 张表对应实体
    │   │   └── mapper/                MyBatis-Plus Mapper
    │   ├── engine/                    兼容引擎、统一计价、槽位定义
    │   ├── service/                   业务逻辑（UserService、AuthService）
    │   │   └── dto/                   服务层入参出参
    │   └── web/
    │       ├── controller/            页面控制器（Home、Auth）
    │       ├── form/                  表单对象与校验
    │       ├── api/                   接口控制器（/api）
    │       └── admin/                 管理后台控制器（/admin）
    ├── main/resources/
    │   ├── application.yml            公共配置
    │   ├── application-dev.yml        H2 内存库
    │   ├── application-mysql.yml      MySQL
    │   ├── db/migration/              MySQL Flyway 迁移
    │   ├── db/migration-h2/           H2 对齐版本（结构须与上面一致）
    │   ├── templates/                 Thymeleaf 页面
    │   └── static/                    静态资源
    └── test/                          JUnit 5
```

## 功能状态

完整模块清单与逐项状态见 **[docs/项目进度.md](docs/项目进度.md)**。此处仅列概览。

| 模块 | 状态 | 说明 |
| --- | --- | --- |
| 工程骨架、分层结构 | 已完成 | PR #5 |
| 11 张表实体与 Mapper | 已完成 | PR #5 |
| Flyway 迁移（MySQL + H2） | 已完成 | PR #5 |
| 统一响应与全局异常 | 已完成 | PR #5 |
| 页面骨架、导航、`/api/health` | 已完成 | PR #5 #16 |
| 文档规范与提交模板 | 已完成 | PR #20 |
| 兼容引擎接口与 11 条规则登记 | 已完成 | PR #7 |
| 兼容规则 11 条（7 block + 4 warn） | 已完成 | PR #7 #8 #18 #27 #28 #29 #30 #31 #32 #33 #34 |
| 用户注册（U01） | 已完成 | PR #9 |
| 登录与 Session（U02） | 已完成 | PR #10 #14 #16 |
| 权限拦截（U03） | 已完成 | PR #15 |
| 硬件库字段/列表/详情/搜索（H01～H05） | 已完成 | PR #26 #50 #54 #59 #56；102 型号、306 别名 |
| 报价快照/统一计价/后台导入（P01～P03） | 已完成 | PR #38 #44 #57；19 条报价快照 |
| 天梯图（P04） | 已完成 | PR #60 |
| 九槽位攒机与实时计价校验（B01/B02） | 已完成 | PR #61 #62 |
| 方案保存/分享/我的配置/收藏（B03/B04/U04/U05） | 已完成 | PR #46 #48 #55 #58 |
| 20 套预置方案（B05：数据+自检+浏览） | 已完成 | PR #67 #71 #72 #73；0 阻断、游客可浏览 |
| 一键改配（B06）、方案广场（B07） | 已完成 | PR #68 #69 |
| AI 导购/解析/降级/解释/日志（A01～A07） | 已完成 | PR #22 #23 #35 #39 #40 #47 #53 |
| 推荐算法（R01～R05） | 已完成 | PR #45 #43 #49 #52 #63 |
| 管理后台（CRUD/报价/规则/AI 配置/统计） | 已完成 | PR #36 #42 #40 #56 #57 #65 |
| 仪表盘（X01） | 已完成 | PR #65 |
| 价格趋势（P05）、数据巡检（X03） | 已完成 | PR #76 #77 |
| AI 调用可靠性修复（测试报告 D1～D6） | 已完成 | PR #80；传输层 OkHttp 多地址回退、AI 日志页、失败分类 |

## 团队约定

### 文档要求（所有组员必须遵守）

1. **每个任务开始前**，在 [docs/计划/](docs/计划/) 下写计划文档，说明范围、设计决策、测试方案，评审后再编码。
2. **每完成一个模块**，更新 [docs/项目进度.md](docs/项目进度.md) 的状态与 PR 编号。
3. **文档随代码一起提交**，同一个 PR 内同时包含代码与文档更新。
4. 详细规范见 [docs/README.md](docs/README.md)。

### 迁移文件约定

- MySQL 迁移放 `db/migration/`，H2 对应版本放 `db/migration-h2/`，**两边结构必须一致**，只允许语法差异（如 JSON 用 CLOB）。
- 编号先认领再动手，避免两人同时创建 `V3`。
- **已合并、已被他人执行的迁移不得改写**，修正用新的迁移文件。
- 每个模块负责自己的表结构，由模块负责人提交迁移。

### 接口约定

- 所有 `/api/**` 与 `/admin/api/**` 返回 `{code, message, data}`，`code=0` 表示成功。
- 未登录访问需要登录的接口返回 **401**；普通用户访问管理接口返回 **403**。
- `POST /api/ai/recommend` 匿名请求必须 401，且**不写调用日志、不消耗模型额度**。

### 公共能力不重复实现

| 能力 | 唯一实现位置 | 其他模块 |
| --- | --- | --- |
| 方案保存/编辑/删除 | 丙的 B03 | 调用，不另写 |
| 统一计价 | 乙的 P02 | 调用，不另写 |
| 兼容校验 | 丙的 engine | 调用，不另写 |
| 权限判断 | 甲的 U03 | 调用，不另写 |

### 提交信息规范

标题格式：`[任务编号] 动词 + 对象`，不超过 50 字符。

```
[U01] 实现用户注册
[C02] 实现主板板型校验
[docs] 进度表增加依赖列
```

正文写清 **需求编号、原因、改动、验证方式**。详见 [docs/团队/GitHub协作与IDEA操作手册.md](docs/团队/GitHub协作与IDEA操作手册.md) 第 8 节。

启用提交模板（每人一次）：

```bash
git config --local commit.template .gitmessage
```

### 提交前检查

```bash
mvn clean package      # 必须通过
git diff --cached       # 确认没有密码、密钥、构建产物
```

## 常见问题

**启动报 H2 表不存在**：确认没有同时指定 `mysql` profile，`dev` 与 `mysql` 二选一。

**MySQL 报 Access denied**：`db/init-local.sql` 里的密码还没替换，或 `DB_PASSWORD` 没传。

**页面中文乱码**：文件须以 UTF-8 保存，Thymeleaf 模板已在 `<meta charset>` 声明。

**端口被占用**：`SERVER_PORT=8081 mvn spring-boot:run`。

**`mvn clean package` 报无法删除 jar**：有 Java 进程正在运行占用文件，先停止服务再构建。
