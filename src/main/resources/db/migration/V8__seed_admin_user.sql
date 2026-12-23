-- V8 初始管理员账号：解决全新部署后无管理员可登录后台的问题
-- 口径：
--   1. 初始账号 username = 'admin'，密码为默认口令 Admin@123456（BCrypt 密文入库，不存明文）；
--   2. 首次登录后应立即修改密码（当前系统无强制改密，属已知限制）；
--   3. 若已存在同名账号则跳过（WHERE NOT EXISTS），不覆盖已有数据；
--   4. 密码哈希由 BCryptPasswordEncoder（$2a$, 强度 10）生成，与注册接口同一算法。
--
-- 与 db/migration-h2/V8__seed_admin_user.sql 内容等价，修改时必须同步。


INSERT INTO app_user (username, password_hash, nickname, role, status)
SELECT 'admin', '$2a$10$v2eN.MHCFRpO.n4/uJWbyeo8FYZ9sLLkQwmmEKA8IikpBG6L83gtm', '系统管理员', 'ADMIN', 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM app_user WHERE username = 'admin');
