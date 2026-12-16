-- H01 硬件样本：MySQL 8.0 版本
-- 与 db/migration-h2/V3__seed_hardware_samples.sql 内容等价，仅语法差异（JSON/CLOB 写法一致，无需改动）。
--
-- 数据核验说明（2026-12-09）
--   参数：取自 AMD / Intel / 华硕 / 技嘉 / 微星 / 先马 / AOC / 乔思博 / 瓦尔基里 / 七彩虹 / 影驰 / 蓝宝石 官网规格页
--   价格：取自京东 / 淘宝 / 拼多多 2026-12-09 商品页，快照 6 小时有效
--   凡未完成核验的型号 ref_price 一律留 NULL 且不出 price 行，用于演示 UNAVAILABLE 与 REFERENCE_PRICE 降级；
--   本文件不写入任何估算价、编造价。细节见《H01 计划书》12.8 节。
--
-- 主键说明：样本使用显式 id 1～28，追加在表末尾，不依赖自增，避免与后续迁移的自增 id 冲突。
--
-- 覆盖矩阵（供丙的 C02/C03 直接引用）
--   FR-CP-01 插槽：OK = 1/2 + 7（AM5）、3 + 5/6（LGA1700）、4 + 8（AM4）；BLOCK = 1/2 + 5/6（AM5 CPU 配 LGA1700 主板）
--   FR-CP-02 内存代数：OK = 7 + 9（DDR5）、5 + 10（DDR4）；BLOCK = 7 + 10（DDR5 主板配 DDR4 内存）
--   FR-CP-03 板型：OK = 5/6/7 + 20/21（MATX 机箱支持）；BLOCK = 5 + 22（MATX 主板配只支持 ITX 的乔思伯 A4）
--   FR-CP-04 显卡长度：OK = 13(304) ≤ 20(330)/21(345)/22(325)；边界 = 304 vs 325
--   FR-CP-05 散热高度：OK = 23(155) ≤ 20(158)；BLOCK = 25(160) > 20(158)、23(155) > 22(71)；无法判断 = 21 缺 maxCoolerHeightMm
--   FR-CP-06 散热插槽：OK = 23 支持 AM5/AM4/LGA1700；BLOCK = 25 仅支持 Intel，配 1/2/4 均不通过
--   FR-CP-07 电源功率：2(65)+12(145)+60=270，需 wattage ≥ 405 → 17(650)/18(550) 为 OK，19(400) 为 BLOCK；无法判断 = 4 缺 tdp
--   FR-CP-08 8pin 供电：OK = 12(1) ≤ 17(2)、14 的 0（不需外接，直接通过）；WARN（提醒，不阻断）= 12 配 19(0)
--   FR-CP-09 分辨率：2K = 26、1080P = 27、4K = 28；低分显卡 + 4K = 14 + 28
--   FR-CP-10 双通道：单条 = 9/10/11（qty=1）；双条 = 11（qty=2）
--   FR-CP-11 M.2 数量：主板 8 只有 1 个 M.2，配 2 块 M2 硬盘（15+16）即触发告警
--   七件套（可组装，无显示器）：2 + 7 + 9 + 12 + 15 + 17 + 20 + 23，全部 block 规则通过、FR-CP-10 单条告警
--

INSERT INTO hardware (id, category, brand, model, params, compat_tags, perf_score, ref_price, status) VALUES
(1,  'CPU', 'AMD', 'Ryzen 7 7700X3D',
 '{"cores":8,"threads":16,"baseClockGhz":4.0}',
 '{"socket":"AM5","tdp":120}', 82, NULL, 1),

(2,  'CPU', 'AMD', 'Ryzen 5 7500F',
 '{"cores":6,"threads":12,"baseClockGhz":3.7}',
 '{"socket":"AM5","tdp":65}', 62, NULL, 1),

(3,  'CPU', 'Intel', 'Core i5-14490F',
 '{"cores":10,"threads":16,"baseClockGhz":2.8}',
 '{"socket":"LGA1700","tdp":65}', 68, NULL, 1),

-- 故意缺 tdp：验证 FR-CP-07「字段存在但键缺失 → 无法判断」，不是漏采，不要补齐
(4,  'CPU', 'AMD', 'Ryzen 5 5600',
 '{"cores":6,"threads":12,"baseClockGhz":3.5}',
 '{"socket":"AM4"}', 55, NULL, 1),

(5,  'MOTHERBOARD', 'ASUS', 'TX GAMING B760M WIFI D4',
 '{"chipset":"B760","memorySlots":4}',
 '{"socket":"LGA1700","memoryType":"DDR4","formFactor":"MATX","m2Slots":2}', 61, NULL, 1),

(6,  'MOTHERBOARD', 'GIGABYTE', 'B760M AORUS ELITE DDR4',
 '{"chipset":"B760","memorySlots":4}',
 '{"socket":"LGA1700","memoryType":"DDR4","formFactor":"MATX","m2Slots":2}', 62, NULL, 1),

(7,  'MOTHERBOARD', 'MSI', 'B650M GAMING WIFI',
 '{"chipset":"B650","memorySlots":2}',
 '{"socket":"AM5","memoryType":"DDR5","formFactor":"MATX","m2Slots":2}', 60, NULL, 1),

-- m2Slots = 1：B550M-A PRO 只有 1 个 M.2，2 个 M.2 的是 ATX 的 B550-A PRO，勿混
(8,  'MOTHERBOARD', 'MSI', 'B550M-A PRO',
 '{"chipset":"B550","memorySlots":2}',
 '{"socket":"AM4","memoryType":"DDR4","formFactor":"MATX","m2Slots":1}', 48, NULL, 1),

(9,  'RAM', 'Gloway', '神武 DDR5 6000 16GB',
 '{"speedMhz":6000,"kitDetail":"单条 16GB"}',
 '{"memoryType":"DDR5","capacityGb":16}', 62, 1899.00, 1),

(10, 'RAM', 'Corsair', '复仇者 LPX 16GB DDR4-3200 C16',
 '{"speedMhz":3200,"kitDetail":"单条 16GB"}',
 '{"memoryType":"DDR4","capacityGb":16}', 50, 999.00, 1),

-- capacityGb 是单条容量：16GB(8G×2) 套装写 8，条数由 build_item.qty 表示
(11, 'RAM', 'KINGBANK', '银爵 DDR4 3200 16GB (8G×2)',
 '{"speedMhz":3200,"kitDetail":"8G×2 套装"}',
 '{"memoryType":"DDR4","capacityGb":8}', 52, 419.00, 1),

(12, 'GPU', 'Colorful', '战斧 GeForce RTX 5060 DUO 8GB',
 '{"vramGb":8,"gpuChip":"RTX 5060"}',
 '{"lengthMm":231,"tdp":145,"powerConnector8pinCount":1}', 60, 2949.00, 1),

-- 长度取不含挡板 304mm（含挡板 316.5mm）；单 8pin，最大功耗 200W
(13, 'GPU', 'GALAX', 'GeForce RTX 5060 Ti 魔刃 OC 8GB',
 '{"vramGb":8,"gpuChip":"RTX 5060 Ti"}',
 '{"lengthMm":304,"tdp":200,"powerConnector8pinCount":1}', 75, 4399.00, 1),

-- 边界样本：不需要外接供电的卡，powerConnector8pinCount 写 0，不是「小于 0」
(14, 'GPU', 'Sapphire', 'Radeon RX 6400 4G D6 白金版',
 '{"vramGb":4,"gpuChip":"RX 6400"}',
 '{"lengthMm":170,"tdp":53,"powerConnector8pinCount":0}', 30, NULL, 1),

(15, 'SSD', 'ZhiTai', 'Ti600 1TB',
 '{"capacityGb":1000,"readSpeedMb":7000}',
 '{"interface":"M2"}', 58, 929.00, 1),

(16, 'SSD', 'BIWIN', 'NV7400 1TB',
 '{"capacityGb":1024,"readSpeedMb":7400}',
 '{"interface":"M2"}', 66, 988.00, 1),

(17, 'PSU', 'Great Wall', 'X6 650W ATX3.1',
 '{"efficiency":"80Plus 金牌","modular":"全模组"}',
 '{"wattage":650,"pcie8pinCount":2}', 58, 349.00, 1),

(18, 'PSU', 'Great Wall', 'PRIME P5 550W',
 '{"efficiency":"80Plus 金牌","modular":"直出"}',
 '{"wattage":550,"pcie8pinCount":2}', 50, NULL, 1),

-- pcie8pinCount = 0：入门 400W 电源无 PCIe 供电口，配独显即触发 FR-CP-08
(19, 'PSU', 'Huntkey', 'JUMPER 400S',
 '{"efficiency":"80Plus 白牌","modular":"非模组"}',
 '{"wattage":400,"pcie8pinCount":0}', 38, NULL, 1),

(20, 'CASE', 'AOC', 'CG391B',
 '{"color":"黑色","sidePanel":"双面玻璃"}',
 '{"supportedFormFactors":["MATX","ITX"],"maxGpuLengthMm":330,"maxCoolerHeightMm":158}', 40, 109.00, 1),

-- 故意缺 maxCoolerHeightMm：验证 FR-CP-05「键缺失 → 无法判断」
(21, 'CASE', 'SAMA', '平头哥 M2',
 '{"color":"黑色","sidePanel":"侧透"}',
 '{"supportedFormFactors":["MATX","ITX"],"maxGpuLengthMm":345}', 38, NULL, 1),

-- 只支持 ITX：MATX 主板配此机箱即 FR-CP-03 阻断；限高 71mm 用于 FR-CP-05 阻断
(22, 'CASE', 'JONSBO', 'A4',
 '{"color":"银色","sidePanel":"钢化玻璃"}',
 '{"supportedFormFactors":["ITX"],"maxGpuLengthMm":325,"maxCoolerHeightMm":71}', 45, NULL, 1),

(23, 'COOLER', 'VALKYRIE', 'CQ125 ARGB BLACK',
 '{"fanSizeMm":120,"noiseDb":31.2}',
 '{"supportedSockets":["LGA1851","LGA1700","LGA1200","AM5","AM4"],"heightMm":155}', 52, 119.00, 1),

(24, 'COOLER', 'Thermalright', 'AX120 R SE',
 '{"fanSizeMm":120,"noiseDb":25.6}',
 '{"supportedSockets":["LGA1700","LGA1200","LGA115X","AM5","AM4"],"heightMm":148}', 48, NULL, 1),

-- Intel 专用扣具：配 AM5/AM4 CPU 即 FR-CP-06 阻断；160mm 高于 CG391B 的 158mm，用于 FR-CP-05 阻断
(25, 'COOLER', 'CoolerMaster', 'T400i',
 '{"fanSizeMm":120}',
 '{"supportedSockets":["LGA1700","LGA1200","LGA115X"],"heightMm":160}', 42, NULL, 1),

(26, 'MONITOR', 'Lecoo', '战27Q',
 '{"panel":"Fast-IPS","refreshHz":210,"responseMs":1}',
 '{"resolution":"2K"}', 60, 698.00, 1),

(27, 'MONITOR', 'Redmi', 'A24 23.8英寸',
 '{"panel":"IPS","refreshHz":75,"responseMs":6}',
 '{"resolution":"1080P"}', 40, NULL, 1),

(28, 'MONITOR', 'Redmi', '27英寸 4K',
 '{"panel":"IPS","refreshHz":60,"responseMs":4}',
 '{"resolution":"4K"}', 65, NULL, 1);

-- ---------------------------------------------------------------------------
-- 别名：每型号 2～3 个，alias_norm 全局唯一（小写、去空格、去连字符、全半角统一）
-- ---------------------------------------------------------------------------
INSERT INTO hardware_alias (hardware_id, alias, alias_norm) VALUES
(1,  '锐龙7 7700X3D', '锐龙77700x3d'),
(1,  'r7 7700x3d', 'r77700x3d'),
(1,  '7700x3d', '7700x3d'),
(2,  '锐龙5 7500F', '锐龙57500f'),
(2,  'r5 7500f', 'r57500f'),
(2,  '7500f', '7500f'),
(3,  'i5 14490F', 'i514490f'),
(3,  '酷睿i5-14490F', '酷睿i514490f'),
(3,  '14490f', '14490f'),
(4,  '锐龙5 5600', '锐龙55600'),
(4,  'r5 5600', 'r55600'),
(4,  '5600', '5600'),
(5,  '天选B760M', '天选b760m'),
(5,  'asus tx b760m', 'asustxb760m'),
(5,  'txgaming b760m wifi d4', 'txgamingb760mwifid4'),
(6,  '小雕B760M', '小雕b760m'),
(6,  'b760m aorus elite d4', 'b760maoruselited4'),
(6,  'aorus b760m', 'aorusb760m'),
(7,  '微星B650M', '微星b650m'),
(7,  'b650m gaming wifi', 'b650mgamingwifi'),
(7,  'msi b650m', 'msib650m'),
(8,  '微星B550M', '微星b550m'),
(8,  'b550m-a pro', 'b550mapro'),
(8,  'msi b550m', 'msib550m'),
(9,  '光威神武', '光威神武'),
(9,  'gloway 神武 ddr5', 'gloway神武ddr5'),
(9,  '神武16g', '神武16g'),
(10, '海盗船复仇者', '海盗船复仇者'),
(10, 'corsair lpx 16g', 'corsairlpx16g'),
(10, '复仇者lpx', '复仇者lpx'),
(11, '金百达银爵', '金百达银爵'),
(11, 'kingbank 银爵', 'kingbank银爵'),
(11, '银爵16g', '银爵16g'),
(12, '5060战斧', '5060战斧'),
(12, '七彩虹5060', '七彩虹5060'),
(12, 'rtx5060 duo', 'rtx5060duo'),
(13, '5060ti魔刃', '5060ti魔刃'),
(13, '影驰5060ti', '影驰5060ti'),
(13, 'rtx5060ti 魔刃', 'rtx5060ti魔刃'),
(14, 'rx6400', 'rx6400'),
(14, '蓝宝石6400', '蓝宝石6400'),
(14, '6400白金版', '6400白金版'),
(15, '致态ti600', '致态ti600'),
(15, 'zhitai ti600 1t', 'zhitaiti6001t'),
(15, 'ti600 1t', 'ti6001t'),
(16, '佰维nv7400', '佰维nv7400'),
(16, 'biwin nv7400 1t', 'biwinnv74001t'),
(16, 'nv7400 1t', 'nv74001t'),
(17, '长城x6', '长城x6'),
(17, 'great wall x6 650w', 'greatwallx6650w'),
(17, 'x6 650w', 'x6650w'),
(18, '长城prime p5', '长城primep5'),
(18, 'prime p5 550w', 'primep5550w'),
(18, '长城550w金牌', '长城550w金牌'),
(19, '航嘉jumper400s', '航嘉jumper400s'),
(19, 'jumper 400s', 'jumper400s'),
(19, '航嘉400w', '航嘉400w'),
(20, 'aoc cg391b', 'aoccg391b'),
(20, 'cg391b黑', 'cg391b黑'),
(20, 'aoc海景房', 'aoc海景房'),
(21, '先马平头哥m2', '先马平头哥m2'),
(21, 'sama 平头哥m2', 'sama平头哥m2'),
(21, '平头哥m2', '平头哥m2'),
(22, '乔思伯a4', '乔思伯a4'),
(22, 'jonsbo a4', 'jonsboa4'),
(22, 'a4 itx', 'a4itx'),
(23, '瓦尔基里cq125', '瓦尔基里cq125'),
(23, 'vk cq125', 'vkcq125'),
(23, 'cq125 argb', 'cq125argb'),
(24, '利民ax120r se', '利民ax120rse'),
(24, 'ax120rse', 'ax120rse'),
(24, '利民ax120', '利民ax120'),
(25, '酷冷t400i', '酷冷t400i'),
(25, 'coolermaster t400i', 'coolermastert400i'),
(25, 't400i', 't400i'),
(26, '来酷战27q', '来酷战27q'),
(26, 'lecoo 战27q', 'lecoo战27q'),
(26, '斗战者27q', '斗战者27q'),
(27, '红米a24', '红米a24'),
(27, 'redmi a24', 'redmia24'),
(27, 'a24显示器', 'a24显示器'),
(28, '红米27 4k', '红米274k'),
(28, 'redmi 27 4k', 'redmi274k'),
(28, '27寸4k', '27寸4k');

-- ---------------------------------------------------------------------------
-- 报价快照：仅写入 2026-12-09 在京东页面核实过的 11 条。
-- expires_at = fetched_at + 6 小时；未核实的型号不出行，避免编造价格。
-- ---------------------------------------------------------------------------
INSERT INTO price (hardware_id, platform, price, shop, url, fetched_at, expires_at) VALUES
(9,  'JD', 1899.00, '光威京东自营旗舰店', NULL, '2026-12-09 10:00:00', '2026-12-09 16:00:00'),
(10, 'JD', 999.00,  '美商海盗船京东自营旗舰店', NULL, '2026-12-09 10:05:00', '2026-12-09 16:05:00'),
(11, 'TAOBAO', 419.00, '金百达存储专营店', NULL, '2026-12-09 10:10:00', '2026-12-09 16:10:00'),
(12, 'JD', 2949.00, '七彩虹京东官方旗舰店', NULL, '2026-12-09 10:15:00', '2026-12-09 16:15:00'),
(13, 'JD', 4399.00, '影驰京东自营旗舰店', NULL, '2026-12-09 10:20:00', '2026-12-09 16:20:00'),
(15, 'JD', 929.00,  '致态京东自营旗舰店', NULL, '2026-12-09 10:25:00', '2026-12-09 16:25:00'),
(16, 'JD', 988.00,  '佰维京东自营旗舰店', NULL, '2026-12-09 10:30:00', '2026-12-09 16:30:00'),
(17, 'JD', 349.00,  '长城京东自营旗舰店', NULL, '2026-12-09 10:35:00', '2026-12-09 16:35:00'),
(20, 'JD', 109.00,  'AOC京东自营旗舰店', NULL, '2026-12-09 10:40:00', '2026-12-09 16:40:00'),
(23, 'JD', 119.00,  '瓦尔基里京东自营旗舰店', NULL, '2026-12-09 10:45:00', '2026-12-09 16:45:00'),
(26, 'JD', 698.00,  '联想京东自营旗舰店', NULL, '2026-12-09 10:50:00', '2026-12-09 16:50:00');
