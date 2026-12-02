-- 在已有 MySQL 8.0 上执行一次，创建 ZjGuide 专用库与账号。
-- 用法：用有建库建用户权限的账号登录后执行，然后按提示替换密码。
-- 不要把本文件中的示例密码用于正式环境。

CREATE DATABASE IF NOT EXISTS zjguide
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_0900_ai_ci;

-- 请先把 'CHANGE_ME' 换成自己的密码，再执行下面两句。
CREATE USER IF NOT EXISTS 'zjguide'@'localhost' IDENTIFIED BY 'CHANGE_ME';
GRANT ALL PRIVILEGES ON zjguide.* TO 'zjguide'@'localhost';

FLUSH PRIVILEGES;

-- 表结构不在此处创建：由应用启动时的 Flyway 自动迁移。
-- 验证：SHOW DATABASES LIKE 'zjguide';
