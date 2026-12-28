-- V11 交付用普通用户账号（仅 delivery profile 加载）
-- 用途：供验收方以普通用户身份走通“选配 → 收藏 → 发布广场 → 分享”等链路。
-- 账号：tester01 / Test@123456（BCrypt，强度 10）
-- 说明：该账号仅用于实训验收，正式部署请删除或修改密码。

INSERT INTO app_user (username, password_hash, nickname, role, created_at)
VALUES ('tester01', '$2a$10$7QHPBrZlLPTS8bQ2CV6sX.w7VOtiCSN1QCDZkBF1aC1yt8Gc6FHW6', '验收用户', 'USER', CURRENT_TIMESTAMP);
