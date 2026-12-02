# ZjGuide

攒机指南 —— 用一句自然语言说清预算和用途，得到能照着买的整机配置单。

> 当前状态：**基础骨架**。工程可构建、可启动，数据库迁移、统一响应、异常处理、分层包结构和 CI 已就位；业务功能尚未实现。
> 需求基线：[需求规格说明书 v1.1](../需求规格说明书.md)　技术任务：[任务分类与三人分工建议](../docs/任务分类与三人分工建议.md)　协作流程：[GitHub 协作与 IDEA 操作手册](../docs/GitHub协作与IDEA操作手册.md)

## 技术栈

| 层面 | 选型 |
| --- | --- |
| 语言 / 运行时 | Java 21 |
| 框架 | Spring Boot 3.3.13 |
| 持久层 | MyBatis-Plus 3.5.9（含 jsqlparser 分页插件） |
| 数据库 | MySQL 8.0；本地快速启动可用 H2 内存库 |
| 迁移 | Flyway |
| 视图 | Thymeleaf + Bootstrap 5 |
| 图表 | ECharts（待接入） |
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
├── db/init-local.sql                  建库建账号脚本（表结构由 Flyway 负责）
├── .env.example                       环境变量样例
├── .github/
│   ├── workflows/ci.yml               推送与 PR 时构建并跑测试
│   ├── pull_request_template.md       PR 模板
│   └── ISSUE_TEMPLATE/task.md         任务 Issue 模板
└── src/
    ├── main/java/com/zjguide/
    │   ├── ZjGuideApplication.java
    │   ├── common/                    统一响应、错误码、业务异常、全局异常处理
    │   ├── config/                    MyBatis-Plus、页面路由、启动自检
    │   ├── domain/
    │   │   ├── entity/                11 张表对应实体
    │   │   └── mapper/                MyBatis-Plus Mapper
    │   ├── engine/                    兼容引擎、统一计价、槽位定义
    │   ├── service/                   业务逻辑层（待填充）
    │   └── web/
    │       ├── controller/            页面控制器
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

## 已完成 / 待实现

| 内容 | 状态 |
| --- | --- |
| Spring Boot 工程与分层包结构 | 已完成 |
| 11 张表的实体与 Mapper | 已完成 |
| Flyway 迁移（MySQL + H2 对齐） | 已完成 |
| 11 条兼容规则种子 | 已完成（仅登记，判定逻辑待实现） |
| 统一响应 `{code,message,data}` 与全局异常处理 | 已完成 |
| 页面骨架、导航、错误页、`/api/health` | 已完成 |
| 启动数据自检（硬件数量） | 已完成（20 套预置 0 阻断校验待补） |
| CI、PR/Issue 模板 | 已完成 |
| 登录注册、硬件库、报价、攒机、兼容判定、AI、推荐、后台 | **待实现** |

## 迁移文件约定

- MySQL 迁移放 `db/migration/`，H2 对应版本放 `db/migration-h2/`，**两边结构必须一致**，只允许语法差异（如 JSON 用 CLOB）。
- 编号先认领再动手，避免两人同时创建 `V3`。
- **已合并、已被他人执行的迁移不得改写**，修正用新的迁移文件。
- 每个模块负责自己的表结构，由模块负责人提交迁移。

## 接口约定

- 所有 `/api/**` 与 `/admin/api/**` 返回 `{code, message, data}`，`code=0` 表示成功。
- 未登录访问需要登录的接口返回 **401**；普通用户访问管理接口返回 **403**。
- `POST /api/ai/recommend` 匿名请求必须 401，且**不写调用日志、不消耗模型额度**。

## 协作

- 分支、PR、审查与同步流程见 [GitHub 协作与 IDEA 操作手册](../docs/GitHub协作与IDEA操作手册.md)。
- 任务拆分与认领见 [任务分类与三人分工建议](../docs/任务分类与三人分工建议.md)。
- 提交前请确保 `mvn clean package` 通过；CI 会在推送和 PR 时自动执行同一命令。

## 常见问题

**启动报 H2 表不存在**：确认没有同时指定 `mysql` profile，`dev` 与 `mysql` 二选一。

**MySQL 报 Access denied**：`db/init-local.sql` 里的密码还没替换，或 `DB_PASSWORD` 没传。

**页面中文乱码**：文件须以 UTF-8 保存，Thymeleaf 模板已在 `<meta charset>` 声明。

**端口被占用**：`SERVER_PORT=8081 mvn spring-boot:run`。
