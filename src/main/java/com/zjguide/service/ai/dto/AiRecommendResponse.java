package com.zjguide.service.ai.dto;

import java.util.ArrayList;
import java.util.List;

/**
 * 推荐响应。
 *
 * <p>stage 决定页面展示哪个区块，fallback 决定是否显示降级横幅。</p>
 */
public class AiRecommendResponse {

    /** 流程阶段。 */
    public enum Stage {
        /** 缺必填项或置信度低，需用户补全 */
        NEED_MORE_INFO,
        /** 解析完整，等待用户确认或修改 */
        CONFIRMED,
        /** 已生成方案 */
        RECOMMENDED
    }

    private Stage stage;

    /** 解析出的结构化需求，供页面回显。 */
    private AiRequirement requirement;

    /** 生成的方案列表。A01 阶段为占位数据，丙 R04 完成后填充真实方案。 */
    private List<Object> builds = new ArrayList<>();

    /** 是否为降级结果：为 true 时页面展示降级横幅；解析未使用模型时由服务层置为 true。 */
    private boolean fallback;

    /** 降级或提示信息，可为空。 */
    private String notice;

    /** 选型解释是否退回了模板文案（A04）。 */
    private boolean explanationFallback;

    /** 选型解释降级说明；正常为 null。 */
    private String explanationNotice;

    public Stage getStage() { return stage; }
    public void setStage(Stage stage) { this.stage = stage; }
    public AiRequirement getRequirement() { return requirement; }
    public void setRequirement(AiRequirement requirement) { this.requirement = requirement; }
    public List<Object> getBuilds() { return builds; }
    public void setBuilds(List<Object> builds) { this.builds = builds; }
    public boolean isFallback() { return fallback; }
    public void setFallback(boolean fallback) { this.fallback = fallback; }
    public String getNotice() { return notice; }
    public void setNotice(String notice) { this.notice = notice; }
    public boolean isExplanationFallback() { return explanationFallback; }
    public void setExplanationFallback(boolean explanationFallback) { this.explanationFallback = explanationFallback; }
    public String getExplanationNotice() { return explanationNotice; }
    public void setExplanationNotice(String explanationNotice) { this.explanationNotice = explanationNotice; }
}
