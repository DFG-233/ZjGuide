-- V9 调整 FR-CP-09 显示器性能匹配阈值（C-3 走查修复）
-- 原因：V2 种子 minScore2K/minScore4K 均为 0，合法性能分 0~100 永不触发瓶颈 WARN，
--       导致「4K 显示器 + 低端显卡」验收步骤无法复现。
-- 口径：2K 最低 40 分、4K 最低 60 分（按 perfScore < minScore 判定 WARN）；
--       与 CompatEngine.MIN_SCORE_2K / MIN_SCORE_4K 及 C03-09 计划书 v1.1 一致。
-- 本迁移只更新规则参数，不改判定逻辑；与 db/migration-h2/V9__update_fr_cp_09_threshold.sql 等价。

UPDATE compat_rule
SET cond = '{"minScore2K": 40, "minScore4K": 60}'
WHERE code = 'FR-CP-09';
