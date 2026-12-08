package com.zjguide.service.ai;

import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.service.ai.dto.AiRecommendRequest;
import com.zjguide.service.ai.dto.AiRecommendResponse;
import com.zjguide.service.ai.dto.AiRequirement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AI 推荐编排服务。
 *
 * <p><strong>当前为 A01 的桩实现</strong>：不做模型调用，用简化规则解析自然语言，
 * 目的是把「输入 → 解析 → 回显 → 确认 → 生成」的页面链路跑通。
 * A02 完成后，{@link #parse} 将替换为真实模型解析，本类其余流程不变。</p>
 */
@Service
public class AiRecommendationService {

    private static final Logger log = LoggerFactory.getLogger(AiRecommendationService.class);

    /** 文本最大长度，与前端 maxlength 一致。 */
    public static final int MAX_TEXT_LENGTH = 500;

    /** 低于此置信度视为需要补全。 */
    public static final double CONFIDENCE_THRESHOLD = 0.6;

    /** 预算合理区间。注意：4060 这类型号数值也落在此区间内，
     *  因此不能只靠区间判断，还需结合单位或上下文关键词。 */
    private static final int MIN_BUDGET = 2000;
    private static final int MAX_BUDGET = 100000;

    /** 匹配预算，支持「5000」「5千」「5000元」「1万」等写法。 */
    private static final Pattern BUDGET_PATTERN =
            Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(万|千|k|K)?\\s*(?:元|块)?");

    private final AiCallLogRecorder callLogRecorder;

    public AiRecommendationService(AiCallLogRecorder callLogRecorder) {
        this.callLogRecorder = callLogRecorder;
    }

    /**
     * 处理推荐请求。
     *
     * @param userId 当前登录用户 id，非空。用于日志与额度控制
     * @param request 请求体
     * @return 推荐响应
     */
    public AiRecommendResponse recommend(Long userId, AiRecommendRequest request) {
        if (userId == null) {
            // 理论上拦截器已挡住，这里是最后一道防线
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "请先登录");
        }

        boolean userConfirmed = request.getRequirement() != null;
        AiRequirement requirement = userConfirmed
                ? request.getRequirement()
                : parse(request.getText());

        refreshCompletion(requirement);

        AiRecommendResponse response = new AiRecommendResponse();
        response.setRequirement(requirement);
        response.setFallback(false);

        if (!requirement.isComplete()) {
            response.setStage(AiRecommendResponse.Stage.NEED_MORE_INFO);
            response.setNotice("还需要补充：" + describeMissing(requirement.getMissingFields()));
            return response;
        }

        if (!userConfirmed) {
            // 解析完整但用户尚未确认，先回显需求让其核对
            response.setStage(AiRecommendResponse.Stage.CONFIRMED);
            response.setNotice("请确认需求无误后生成方案");
            return response;
        }

        // 已确认，进入生成。方案由丙 R04 实现，此处返回占位
        response.setStage(AiRecommendResponse.Stage.RECOMMENDED);
        response.setBuilds(new ArrayList<>());
        response.setNotice("方案生成功能开发中，当前为占位展示");
        callLogRecorder.record(userId, request.getText(), requirement, "SUCCESS");
        return response;
    }

    /**
     * 从自然语言中解析结构化需求。
     *
     * <p><strong>TODO A02</strong>：替换为模型调用。当前用正则与关键词做最简识别。</p>
     */
    AiRequirement parse(String text) {
        AiRequirement requirement = new AiRequirement();
        if (!StringUtils.hasText(text)) {
            requirement.setConfidence(0.0);
            requirement.setMissingFields(List.of("budget", "purpose"));
            return requirement;
        }

        String normalized = text.trim();
        requirement.setExtraNote(normalized);

        Integer budget = extractBudget(normalized);
        if (budget != null) {
            requirement.setBudget(budget);
        }
        requirement.setPurpose(extractPurpose(normalized));
        requirement.setResolution(extractResolution(normalized));
        requirement.setWithMonitor(!containsAny(normalized, "不要显示器", "不需要显示器", "不含显示器"));

        // 桩实现的置信度：识别到预算与明确用途即视为可信
        boolean hasBudget = budget != null;
        boolean hasPurpose = requirement.getPurpose() != Purpose.GENERAL;
        requirement.setConfidence(hasBudget && hasPurpose ? 0.9 : hasBudget || hasPurpose ? 0.65 : 0.3);
        return requirement;
    }

    /** 补全检测：把缺失项写入 missingFields。 */
    private void refreshCompletion(AiRequirement requirement) {
        List<String> missing = new ArrayList<>();
        if (requirement.getBudget() == null || requirement.getBudget() <= 0) {
            missing.add("budget");
        }
        if (requirement.getPurpose() == null || requirement.getPurpose() == Purpose.GENERAL) {
            missing.add("purpose");
        }
        if (requirement.getConfidence() == null || requirement.getConfidence() < CONFIDENCE_THRESHOLD) {
            if (missing.isEmpty()) {
                missing.add("description");
            }
        }
        requirement.setMissingFields(missing);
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
                // 判定依据是「有没有明确的预算标记」：
                //   1) 带单位：万 / 千 / k / 元 / 块
                //   2) 数字前后紧邻预算关键词：预算、块钱、以内、左右、不超过等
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

    private String describeMissing(List<String> missing) {
        List<String> labels = new ArrayList<>();
        for (String field : missing) {
            switch (field) {
                case "budget" -> labels.add("预算");
                case "purpose" -> labels.add("用途（办公/游戏/剪辑）");
                case "description" -> labels.add("更具体的需求描述");
                default -> labels.add(field);
            }
        }
        return String.join("、", labels);
    }
}
