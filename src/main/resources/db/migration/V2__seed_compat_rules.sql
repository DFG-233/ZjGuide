-- 11 条兼容判定规则种子：建表即登记，阈值与文案可由后台维护。
-- 判定逻辑在 java 中，本表 cond 只存参数，禁止放可执行表达式。

INSERT INTO compat_rule (code, level, cond, message_template, enabled) VALUES
('FR-CP-01', 'BLOCK', '{}', 'CPU 插槽与主板插槽不匹配', 1),
('FR-CP-02', 'BLOCK', '{}', '内存代数与主板内存类型不匹配', 1),
('FR-CP-03', 'BLOCK', '{}', '主板板型超出机箱支持范围', 1),
('FR-CP-04', 'BLOCK', '{}', '显卡长度超过机箱限长', 1),
('FR-CP-05', 'BLOCK', '{}', '散热器高度超过机箱限高', 1),
('FR-CP-06', 'BLOCK', '{}', '散热器不支持当前 CPU 插槽', 1),
('FR-CP-07', 'BLOCK', '{"safetyFactor": 1.5, "extraWatt": 60}', '电源功率不足以支撑整机功耗', 1),
('FR-CP-08', 'WARN', '{}', '电源 8pin 供电接口数量不足', 1),
('FR-CP-09', 'WARN', '{"minScore2K": 0, "minScore4K": 0}', '显示器分辨率可能对显卡造成瓶颈', 1),
('FR-CP-10', 'WARN', '{}', '建议使用两条内存组建双通道', 1),
('FR-CP-11', 'WARN', '{}', '主板 M.2 接口数量少于固态数量', 1);
