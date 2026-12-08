package com.zjguide.service.ai.dto;

import com.zjguide.service.ai.Purpose;

import java.util.ArrayList;
import java.util.List;

/**
 * 结构化需求：自然语言解析后的结果。
 *
 * <p>这是 A02（模型解析）与 A01（页面回显）之间的接口契约，
 * 也是丙 R01（候选筛选）的输入。字段变更需三方确认。</p>
 */
public class AiRequirement {

    /** 预算，单位元。缺失时为 null，不得填入默认值。 */
    private Integer budget;

    /** 用途。 */
    private Purpose purpose;

    /** 目标分辨率：FHD / 2K / 4K，可为空。 */
    private String resolution;

    /** 是否包含显示器，默认 true。 */
    private Boolean withMonitor = Boolean.TRUE;

    /** 品牌偏好，自由文本。 */
    private String brandPreference;

    /** 附加说明。 */
    private String extraNote;

    /** 解析置信度，0~1。A01 桩实现固定 0.9。 */
    private Double confidence;

    /**
     * 缺失的必填字段名，如 budget、purpose。
     *
     * <p>为空表示信息完整可以生成；非空时页面提示补全，
     * 不擅自假设默认值（验收第 14 条）。</p>
     */
    private List<String> missingFields = new ArrayList<>();

    public Integer getBudget() { return budget; }
    public void setBudget(Integer budget) { this.budget = budget; }
    public Purpose getPurpose() { return purpose; }
    public void setPurpose(Purpose purpose) { this.purpose = purpose; }
    public String getResolution() { return resolution; }
    public void setResolution(String resolution) { this.resolution = resolution; }
    public Boolean getWithMonitor() { return withMonitor; }
    public void setWithMonitor(Boolean withMonitor) { this.withMonitor = withMonitor; }
    public String getBrandPreference() { return brandPreference; }
    public void setBrandPreference(String brandPreference) { this.brandPreference = brandPreference; }
    public String getExtraNote() { return extraNote; }
    public void setExtraNote(String extraNote) { this.extraNote = extraNote; }
    public Double getConfidence() { return confidence; }
    public void setConfidence(Double confidence) { this.confidence = confidence; }
    public List<String> getMissingFields() { return missingFields; }
    public void setMissingFields(List<String> missingFields) { this.missingFields = missingFields; }

    /** 是否可直接生成方案。 */
    public boolean isComplete() {
        return missingFields == null || missingFields.isEmpty();
    }
}
