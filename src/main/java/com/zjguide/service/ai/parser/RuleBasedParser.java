package com.zjguide.service.ai.parser;

import com.zjguide.service.ai.Purpose;
import com.zjguide.service.ai.dto.AiRequirement;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 基于关键词与正则的规则解析。
 *
 * <p>由 A01 的 {@code AiRecommendationService.parse()} 迁移而来，作为：
 * <ul>
 *   <li>未配置模型时的默认解析器</li>
 *   <li>模型调用失败时的兜底</li>
 * </ul></p>
 */
@Component
public class RuleBasedParser implements RequirementParser {

    /** 匹配「5000」「1万」「6千」等写法。 */
    private static final Pattern BUDGET_PATTERN =
            Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(万|千|k|K)?");

    /** 预算合理区间。4060 这类型号数值也在此区间内，因此还需结合上下文判断。 */
    private static final int MIN_BUDGET = 2000;
    private static final int MAX_BUDGET = 100000;

    @Override
    public Optional<AiRequirement> parse(String text) {
        if (!StringUtils.hasText(text)) {
            return Optional.empty();
        }
        String normalized = text.trim();

        AiRequirement requirement = new AiRequirement();
        requirement.setExtraNote(normalized);

        Integer budget = extractBudget(normalized);
        if (budget != null) {
            requirement.setBudget(budget);
        }
        requirement.setPurpose(extractPurpose(normalized));
        requirement.setResolution(extractResolution(normalized));
        requirement.setWithMonitor(!containsAny(normalized, "不要显示器", "不需要显示器", "不含显示器"));

        boolean hasBudget = budget != null;
        boolean hasPurpose = requirement.getPurpose() != Purpose.GENERAL;
        requirement.setConfidence(hasBudget && hasPurpose ? 0.9 : hasBudget || hasPurpose ? 0.65 : 0.3);

        return Optional.of(requirement);
    }

    @Override
    public String name() {
        return "rule-based";
    }

    private Integer extractBudget(String text) {
        Matcher matcher = BUDGET_PATTERN.matcher(text);
        while (matcher.find()) {
            try {
                double value = Double.parseDouble(matcher.group(1));
                String unit = matcher.group(2);
                if ("万".equals(unit)) {
                    value *= 10000;
                } else if ("千".equals(unit) || "k".equalsIgnoreCase(unit)) {
                    value *= 1000;
                }

                // 单纯用数值区间无法区分预算与型号：4060 既是显卡型号也是合理预算。
                // 判定依据是「有没有明确的预算标记」。
                boolean hasUnit = unit != null;
                boolean hasBudgetContext = isBudgetContext(text, matcher.start(), matcher.end());

                if (!hasUnit && !hasBudgetContext) {
                    continue;
                }
                if (value >= MIN_BUDGET && value <= MAX_BUDGET) {
                    return (int) value;
                }
            } catch (NumberFormatException ignored) {
                // 继续找下一个候选
            }
        }
        return null;
    }

    /** 数字附近是否出现预算相关词。 */
    private boolean isBudgetContext(String text, int start, int end) {
        int from = Math.max(0, start - 6);
        int to = Math.min(text.length(), end + 6);
        String window = text.substring(from, to);
        return containsAny(window, "预算", "以内", "左右", "不超过", "大概", "块钱", "元", "块", "最多", "花");
    }

    private Purpose extractPurpose(String text) {
        if (containsAny(text, "办公", "文档", "上网", "学习", "网课")) {
            return Purpose.OFFICE;
        }
        if (containsAny(text, "游戏", "打游戏", "电竞", "LOL", "吃鸡")) {
            return Purpose.GAMING;
        }
        if (containsAny(text, "剪辑", "渲染", "设计", "PR", "AE", "建模")) {
            return Purpose.EDITING;
        }
        return Purpose.GENERAL;
    }

    private String extractResolution(String text) {
        if (containsAny(text, "4K", "4k")) {
            return "4K";
        }
        if (containsAny(text, "2K", "2k", "1440")) {
            return "2K";
        }
        if (containsAny(text, "1080", "FHD", "1080P", "1080p")) {
            return "FHD";
        }
        return null;
    }

    private boolean containsAny(String text, String... keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }
}
