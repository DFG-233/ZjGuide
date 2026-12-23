-- V8 初始管理员账号：H2 版本（供 dev / test profile 使用）
-- 内容与 db/migration/V8__seed_admin_user.sql 等价。

INSERT INTO app_user (username, password_hash, nickname, role, status)
SELECT 'admin', '$2a$10$v2eN.MHCFRpO.n4/uJWbyeo8FYZ9sLLkQwmmEKA8IikpBG6L83gtm', '系统管理员', 'ADMIN', 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM app_user WHERE username = 'admin');
