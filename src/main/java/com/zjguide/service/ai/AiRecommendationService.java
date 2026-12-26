package com.zjguide.service.ai;

import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.engine.RecommendedBuild;
import com.zjguide.service.RecommendResultService;
import com.zjguide.service.ai.dto.AiRecommendRequest;
import com.zjguide.service.ai.dto.AiRecommendResponse;
import com.zjguide.service.ai.dto.AiRequirement;
import com.zjguide.service.ai.explain.AiExplainService;
import com.zjguide.service.ai.explain.ExplainOutcome;
import com.zjguide.service.ai.parser.LlmParseOutcome;
import com.zjguide.service.ai.parser.LlmParser;
import com.zjguide.service.ai.parser.ParseResult;
import com.zjguide.service.ai.parser.RuleBasedParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * AI 推荐编排服务。
 *
 * <p>负责「输入 → 解析 → 回显 → 确认 → 生成」的流程推进。</p>
 *
 * <h2>解析策略（A02）</h2>
 * <p>优先用模型解析（{@link LlmParser}），不可用时回退到规则解析（{@link RuleBasedParser}）。
 * 回退发生时由 {@link ParseResult#fallback()} 显式标记，响应层据此设置 fallback 提示（A03）。</p>
 *
 * <h2>调用日志（A05）</h2>
 * <p>每个已登录推荐请求写一条 {@code ai_call_log}：模型、tokens、延迟、状态、错误信息与结构化需求。</p>
 */
@Service
public class AiRecommendationService {

    private static final Logger log = LoggerFactory.getLogger(AiRecommendationService.class);

    /** 文本最大长度，与前端 maxlength 一致。 */
    public static final int MAX_TEXT_LENGTH = 500;

    /** 低于此置信度视为需要补全。 */
    public static final double CONFIDENCE_THRESHOLD = 0.6;

    public static final String STATUS_SUCCESS = "SUCCESS";
    public static final String STATUS_FALLBACK = "FALLBACK";
    public static final String STATUS_FAILED = "FAILED";

    private final AiCallLogRecorder callLogRecorder;
    private final LlmParser llmParser;
    private final RuleBasedParser ruleBasedParser;
    private final RecommendResultService recommendResultService;
    private final AiExplainService explainService;

    @Autowired
    public AiRecommendationService(AiCallLogRecorder callLogRecorder,
                                   LlmParser llmParser,
                                   RuleBasedParser ruleBasedParser,
                                   RecommendResultService recommendResultService,
                                   AiExplainService explainService) {
        this.callLogRecorder = callLogRecorder;
        this.llmParser = llmParser;
        this.ruleBasedParser = ruleBasedParser;
        this.recommendResultService = recommendResultService;
        this.explainService = explainService;
    }

    /** 兼容旧测试构造：不带 R04/A04 能力，生成阶段返回空方案。 */
    AiRecommendationService(AiCallLogRecorder callLogRecorder,
                            LlmParser llmParser,
                            RuleBasedParser ruleBasedParser) {
        this(callLogRecorder, llmParser, ruleBasedParser, null, null);
    }

    /** 内部解析结果：对外契约 + 调用日志元数据。 */
    private record Parsed(ParseResult result, String model, Integer tokens,
                          Integer latencyMs, String errorMessage, String logStatus) {
    }

    /**
     * 处理推荐请求。
     *
     * @param userId  当前登录用户 id，非空。用于日志与额度控制
     * @param request 请求体
     * @return 推荐响应
     */
    public AiRecommendResponse recommend(Long userId, AiRecommendRequest request) {
        if (userId == null) {
            // 理论上拦截器已挡住，这里是最后一道防线
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "请先登录");
        }

        boolean userConfirmed = request.getRequirement() != null;
        String requestText = request.getText();

        Parsed parsed;
        try {
            parsed = userConfirmed
                    ? new Parsed(new ParseResult(request.getRequirement(), !llmParser.isModelAvailable()),
                            null, null, null, null, STATUS_SUCCESS)
                    : parseWithLog(requestText);
        } catch (RuntimeException ex) {
            callLogRecorder.record(userId, requestText, null, null, null, null,
                    STATUS_FAILED, describeError(ex));
            throw ex;
        }

        AiRequirement requirement = parsed.result().requirement();
        try {
            refreshCompletion(requirement);

            AiRecommendResponse response = new AiRecommendResponse();
            response.setRequirement(requirement);
            response.setFallback(parsed.result().fallback());

            if (!requirement.isComplete()) {
                response.setStage(AiRecommendResponse.Stage.NEED_MORE_INFO);
                response.setNotice("还需要补充：" + describeMissing(requirement.getMissingFields()));
                recordLog(userId, requestText, requirement, parsed);
                return response;
            }

            if (!userConfirmed) {
                // 解析完整但用户尚未确认，先回显需求让其核对
                response.setStage(AiRecommendResponse.Stage.CONFIRMED);
                response.setNotice("请确认需求无误后生成方案");
                recordLog(userId, requestText, requirement, parsed);
                return response;
            }

            // 已确认，进入生成：调用丙 R04 产出真实方案（最多三套）
            response.setStage(AiRecommendResponse.Stage.RECOMMENDED);
            List<RecommendedBuild> builds = recommendResultService == null
                    ? List.of() : recommendResultService.recommend(requirement);
            ExplainOutcome explained = builds.isEmpty() || explainService == null
                    ? new ExplainOutcome(builds, false)
                    : explainService.explain(requirement, builds);
            response.setBuilds(new ArrayList<>(explained.builds()));
            response.setExplanationFallback(explained.fallback());
            response.setExplanationNotice(explained.fallback() ? "部分选型理由使用模板文案" : null);
            response.setNotice(builds.isEmpty()
                    ? "当前预算与条件下没有可用方案，请调整预算或需求后重试"
                    : (parsed.result().fallback() ? "AI 服务不可用，已使用规则推荐" : null));
            recordLog(userId, requestText, requirement, parsed);
            return response;
        } catch (RuntimeException ex) {
            callLogRecorder.record(userId, requestText, requirement, parsed.model(),
                    parsed.tokens(), parsed.latencyMs(), STATUS_FAILED, describeError(ex));
            throw ex;
        }
    }

    private void recordLog(Long userId, String requestText, AiRequirement requirement, Parsed parsed) {
        callLogRecorder.record(userId, requestText, requirement,
                parsed.model(), parsed.tokens(), parsed.latencyMs(),
                parsed.logStatus(), parsed.errorMessage());
    }

    /**
     * 解析需求：优先模型，失败回退规则。
     *
     * <p><strong>这条回退链是 A02 的核心</strong>：没有配置密钥、调用超时、
     * 模型返回非法 JSON 等情况都不会让用户看到错误，只是解析质量降级。
     *
     * <p>本方法显式返回 {@link ParseResult}：是否走了降级路径由 fallback 标记表达，
     * 不从置信度反推。空文本直接返回缺失字段，不算模型降级。</p>
     */
    ParseResult parse(String text) {
        return parseWithLog(text).result();
    }

    private Parsed parseWithLog(String text) {
        if (!StringUtils.hasText(text)) {
            AiRequirement empty = new AiRequirement();
            empty.setConfidence(0.0);
            empty.setMissingFields(List.of("budget", "purpose"));
            return new Parsed(new ParseResult(empty, false),
                    null, null, null, "输入为空", STATUS_FALLBACK);
        }

        LlmParseOutcome outcome = llmParser.parseOutcome(text);
        if (outcome.requirement().isPresent()) {
            log.debug("需求解析使用：llm");
            return new Parsed(new ParseResult(outcome.requirement().get(), false),
                    outcome.model(), outcome.tokens(), outcome.latencyMs(), null, STATUS_SUCCESS);
        }

        log.debug("需求解析使用：rule-based（模型不可用）");
        AiRequirement fromRule = ruleBasedParser.parse(text).orElseGet(() -> {
            AiRequirement fallback = new AiRequirement();
            fallback.setExtraNote(text.trim());
            fallback.setConfidence(0.0);
            return fallback;
        });
        String error = StringUtils.hasText(outcome.errorMessage()) ? outcome.errorMessage() : "模型不可用";
        return new Parsed(new ParseResult(fromRule, true),
                outcome.model(), outcome.tokens(), outcome.latencyMs(), error, STATUS_FALLBACK);
    }

    private String describeError(Throwable ex) {
        String message = ex.getMessage();
        String text = ex.getClass().getSimpleName() + (StringUtils.hasText(message) ? ": " + message : "");
        return text.length() > 500 ? text.substring(0, 500) : text;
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
