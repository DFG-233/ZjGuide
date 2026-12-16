package com.zjguide.domain;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.engine.CompatEngine;
import com.zjguide.engine.CompatLevel;
import com.zjguide.engine.CompatResult;
import com.zjguide.engine.Slot;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * V3 硬件样本与字段口径校验。
 *
 * <p>按团队约定真实连库执行（H2，Flyway 跑 db/migration-h2），不使用 mock。
 * 断言覆盖《H01 计划书》6.1 节全部用例，另外补一条「样本能触发规则」的联调用例，
 * 作为乙丙交接的验收证据。</p>
 */
@SpringBootTest
class HardwareSeedTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** 第 4.3 节的六个枚举与九类 category。 */
    private static final Set<String> CATEGORIES = Set.of(
            "CPU", "MOTHERBOARD", "RAM", "GPU", "SSD", "PSU", "CASE", "COOLER", "MONITOR");
    private static final Set<String> FORM_FACTORS = Set.of("ATX", "MATX", "ITX");
    private static final Set<String> MEMORY_TYPES = Set.of("DDR4", "DDR5");
    private static final Set<String> INTERFACES = Set.of("M2", "SATA");
    private static final Set<String> RESOLUTIONS = Set.of("1080P", "2K", "4K");
    private static final Set<String> PLATFORMS = Set.of("JD", "TAOBAO", "PDD");

    /** 第 4.2 节冻结的 compat_tags 键名白名单，出现未登记键即失败。 */
    private static final Set<String> COMPAT_KEYS = Set.of(
            "socket", "tdp", "memoryType", "formFactor", "m2Slots", "capacityGb",
            "lengthMm", "powerConnector8pinCount", "interface", "wattage", "pcie8pinCount",
            "supportedFormFactors", "maxGpuLengthMm", "maxCoolerHeightMm",
            "supportedSockets", "heightMm", "resolution");

    private static final Set<String> INTEGER_KEYS = Set.of(
            "tdp", "m2Slots", "capacityGb", "lengthMm", "powerConnector8pinCount",
            "wattage", "pcie8pinCount", "maxGpuLengthMm", "maxCoolerHeightMm", "heightMm");

    private static final Set<String> ARRAY_KEYS = Set.of("supportedFormFactors", "supportedSockets");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private CompatEngine compatEngine;

    @Test
    void seedCountShouldReachTwenty() {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from hardware where status = 1", Integer.class);
        assertNotNull(count);
        assertTrue(count >= 20, "在售硬件样本应不少于 20 条，实际 " + count);
    }

    @Test
    void eachCategoryShouldHaveAtLeastTwoSamples() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        jdbcTemplate.query("select category, count(*) as c from hardware group by category",
                rs -> {
                    counts.put(rs.getString("category"), rs.getInt("c"));
                });
        assertEquals(CATEGORIES, new HashSet<>(counts.keySet()), "样本 category 必须正好落在九类枚举内");
        CATEGORIES.forEach(category -> assertTrue(counts.getOrDefault(category, 0) >= 2,
                "类目 " + category + " 至少需要 2 条样本，实际 " + counts.getOrDefault(category, 0)));
    }

    @Test
    void fixedColumnsShouldBeFilledAndUnique() {
        Integer blank = jdbcTemplate.queryForObject(
                "select count(*) from hardware where category is null or brand is null or model is null "
                        + "or category = '' or brand = '' or model = ''", Integer.class);
        assertEquals(0, blank, "category / brand / model 不允许为空");

        Integer duplicated = jdbcTemplate.queryForObject(
                "select count(*) from (select brand, model from hardware group by brand, model "
                        + "having count(*) > 1) t", Integer.class);
        assertEquals(0, duplicated, "(brand, model) 必须唯一");
    }

    @Test
    void refPriceShouldNeverBeZero() {
        Integer zero = jdbcTemplate.queryForObject(
                "select count(*) from hardware where ref_price = 0", Integer.class);
        assertEquals(0, zero, "ref_price 没有报价时必须留空，不能填 0");
    }

    @Test
    void jsonColumnsShouldBeParsableObjects() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select id, compat_tags, params from hardware");
        for (Map<String, Object> row : rows) {
            Object id = row.get("id");
            assertTrue(isJsonObject(row.get("compat_tags")), "hardware " + id + " 的 compat_tags 不是合法 JSON 对象");
            if (row.get("params") != null) {
                assertTrue(isJsonObject(row.get("params")), "hardware " + id + " 的 params 不是合法 JSON 对象");
            }
        }
    }

    @Test
    void compatTagKeysShouldStayInWhitelist() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("select id, compat_tags from hardware");
        for (Map<String, Object> row : rows) {
            JsonNode node = readJson(row.get("compat_tags"));
            assertNotNull(node, "hardware " + row.get("id") + " 的 compat_tags 无法解析");
            node.fieldNames().forEachRemaining(key -> assertTrue(COMPAT_KEYS.contains(key),
                    "hardware " + row.get("id") + " 出现未登记的 compat_tags 键：" + key));
        }
    }

    @Test
    void compatTagValuesShouldMatchDeclaredTypes() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("select id, compat_tags from hardware");
        for (Map<String, Object> row : rows) {
            Object id = row.get("id");
            JsonNode node = readJson(row.get("compat_tags"));
            assertNotNull(node);
            node.fields().forEachRemaining(entry -> {
                String key = entry.getKey();
                JsonNode value = entry.getValue();
                if (INTEGER_KEYS.contains(key)) {
                    assertTrue(value.isInt(), "hardware " + id + " 的 " + key + " 应为整数，实际 " + value);
                } else if (ARRAY_KEYS.contains(key)) {
                    assertTrue(value.isArray() && !value.isEmpty(),
                            "hardware " + id + " 的 " + key + " 应为非空数组，实际 " + value);
                    value.forEach(item -> assertTrue(item.isTextual(),
                            "hardware " + id + " 的 " + key + " 数组元素应为字符串"));
                } else {
                    assertTrue(value.isTextual(), "hardware " + id + " 的 " + key + " 应为字符串，实际 " + value);
                }
            });
        }
    }

    @Test
    void enumValuesShouldStayInWhitelist() {
        assertEnumColumn("formFactor", FORM_FACTORS);
        assertEnumColumn("memoryType", MEMORY_TYPES);
        assertEnumColumn("interface", INTERFACES);
        assertEnumColumn("resolution", RESOLUTIONS);

        List<String> platforms = jdbcTemplate.queryForList(
                "select distinct platform from price", String.class);
        platforms.forEach(platform -> assertTrue(PLATFORMS.contains(platform),
                "price.platform 只允许 JD / TAOBAO / PDD，实际 " + platform));
    }

    @Test
    void missingKeySamplesShouldExist() {
        Integer cpuWithoutTdp = jdbcTemplate.queryForObject(
                "select count(*) from hardware where category = 'CPU' "
                        + "and (compat_tags is null or compat_tags not like '%\"tdp\"%')", Integer.class);
        assertTrue(cpuWithoutTdp != null && cpuWithoutTdp >= 1,
                "必须保留一条缺 tdp 的 CPU，用于验证 FR-CP-07 的「无法判断」");

        Integer gpuWithoutPower = jdbcTemplate.queryForObject(
                "select count(*) from hardware where category = 'GPU' "
                        + "and compat_tags like '%\"powerConnector8pinCount\":0%'", Integer.class);
        assertTrue(gpuWithoutPower != null && gpuWithoutPower >= 1,
                "必须保留一条 powerConnector8pinCount = 0 的显卡，验证「0 不等于缺键」");

        Integer caseWithoutCoolerHeight = jdbcTemplate.queryForObject(
                "select count(*) from hardware where category = 'CASE' "
                        + "and (compat_tags is null or compat_tags not like '%\"maxCoolerHeightMm\"%')", Integer.class);
        assertTrue(caseWithoutCoolerHeight != null && caseWithoutCoolerHeight >= 1,
                "必须保留一条缺 maxCoolerHeightMm 的机箱，用于验证 FR-CP-05 的「无法判断」");
    }

    @Test
    void aliasesShouldBeCompleteAndNormalized() {
        Integer lonely = jdbcTemplate.queryForObject(
                "select count(*) from hardware h where (select count(*) from hardware_alias a "
                        + "where a.hardware_id = h.id) < 2", Integer.class);
        assertEquals(0, lonely, "每个型号至少需要 2 个别名");

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select hardware_id, alias, alias_norm from hardware_alias");
        Set<String> norms = new HashSet<>();
        for (Map<String, Object> row : rows) {
            String alias = (String) row.get("alias");
            String aliasNorm = (String) row.get("alias_norm");
            assertTrue(norms.add(aliasNorm), "alias_norm 重复：" + aliasNorm);
            assertEquals(normalize(alias), aliasNorm,
                    "别名 " + alias + " 的归一化值应为 " + normalize(alias));
        }
    }

    @Test
    void seedSamplesShouldDriveCompatEngine() {
        // 七件套（无显示器）：2 + 7 + 9 + 12 + 15 + 17 + 20 + 23，三条已实现规则应全部通过
        Map<Slot, Hardware> buildable = new EnumMap<>(Slot.class);
        buildable.put(Slot.CPU, load(2));
        buildable.put(Slot.MOTHERBOARD, load(7));
        buildable.put(Slot.RAM, load(9));
        buildable.put(Slot.GPU, load(12));
        buildable.put(Slot.SSD, load(15));
        buildable.put(Slot.PSU, load(17));
        buildable.put(Slot.CASE, load(20));
        buildable.put(Slot.COOLER, load(23));
        assertEquals(8, buildable.size(), "七件套应含 8 个槽位（显示器不计）");
        List<CompatResult> okResults = compatEngine.check(buildable);
        for (String ruleCode : List.of("FR-CP-01", "FR-CP-02", "FR-CP-03")) {
            assertEquals(CompatLevel.OK, resultByRuleCode(okResults, ruleCode).level(),
                    ruleCode + " 在可组装七件套上应通过：" + resultByRuleCode(okResults, ruleCode).message());
        }

        // 冲突组合：AM5 CPU + LGA1700 主板 + DDR5 内存 + 只支持 ITX 的机箱，三条规则应全部阻断
        Map<Slot, Hardware> conflicted = new EnumMap<>(Slot.class);
        conflicted.put(Slot.CPU, load(1));
        conflicted.put(Slot.MOTHERBOARD, load(5));
        conflicted.put(Slot.RAM, load(9));
        conflicted.put(Slot.CASE, load(22));
        List<CompatResult> blockResults = compatEngine.check(conflicted);
        for (String ruleCode : List.of("FR-CP-01", "FR-CP-02", "FR-CP-03")) {
            assertEquals(CompatLevel.BLOCK, resultByRuleCode(blockResults, ruleCode).level(),
                    ruleCode + " 在冲突组合上应阻断：" + resultByRuleCode(blockResults, ruleCode).message());
        }
    }

    @Test
    void priceRowsShouldCarryValidSnapshot() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select hardware_id, price, fetched_at, expires_at from price");
        assertFalse(rows.isEmpty(), "报价样本不应为空");
        for (Map<String, Object> row : rows) {
            BigDecimal price = (BigDecimal) row.get("price");
            assertTrue(price != null && price.compareTo(BigDecimal.ZERO) > 0,
                    "hardware " + row.get("hardware_id") + " 的报价必须大于 0");
            assertNotNull(row.get("fetched_at"), "fetched_at 不允许为空");
            assertNotNull(row.get("expires_at"), "expires_at 不允许为空");
        }
    }

    private void assertEnumColumn(String key, Set<String> allowed) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("select id, compat_tags from hardware");
        for (Map<String, Object> row : rows) {
            JsonNode node = readJson(row.get("compat_tags"));
            if (node == null || !node.hasNonNull(key)) {
                continue;
            }
            String value = node.get(key).asText();
            assertTrue(allowed.contains(value),
                    "hardware " + row.get("id") + " 的 " + key + " 取值越界：" + value);
        }
    }

    private Hardware load(long id) {
        Hardware hardware = jdbcTemplate.queryForObject(
                "select id, category, brand, model, params, compat_tags, perf_score, ref_price, status "
                        + "from hardware where id = ?",
                (rs, rowNum) -> {
                    Hardware item = new Hardware();
                    item.setId(rs.getLong("id"));
                    item.setCategory(rs.getString("category"));
                    item.setBrand(rs.getString("brand"));
                    item.setModel(rs.getString("model"));
                    item.setParams(rs.getString("params"));
                    item.setCompatTags(rs.getString("compat_tags"));
                    item.setPerfScore(rs.getInt("perf_score"));
                    item.setRefPrice(rs.getBigDecimal("ref_price"));
                    item.setStatus(rs.getInt("status"));
                    return item;
                }, id);
        assertNotNull(hardware, "样本 id=" + id + " 不存在，V3 迁移未生效");
        return hardware;
    }

    private CompatResult resultByRuleCode(List<CompatResult> results, String ruleCode) {
        return results.stream()
                .filter(result -> ruleCode.equals(result.ruleCode()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("缺少规则结果：" + ruleCode));
    }

    private boolean isJsonObject(Object raw) {
        JsonNode node = readJson(raw);
        return node != null && node.isObject();
    }

    private JsonNode readJson(Object raw) {
        if (raw == null) {
            return null;
        }
        try {
            JsonNode node = MAPPER.readTree(raw.toString());
            return node != null && node.isObject() ? node : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** 别名归一化口径：统一小写、去空格、去连字符、全角转半角。 */
    private String normalize(String text) {
        StringBuilder builder = new StringBuilder();
        for (char ch : text.toCharArray()) {
            if (ch == ' ' || ch == '\u3000' || ch == '-' || ch == '_') {
                continue;
            }
            if (ch >= '\uFF01' && ch <= '\uFF5E') {
                ch = (char) (ch - 0xFEE0);
            }
            builder.append(Character.toLowerCase(ch));
        }
        return builder.toString();
    }
}
