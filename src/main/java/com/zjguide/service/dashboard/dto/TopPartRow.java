package com.zjguide.service.dashboard.dto;

/** 热门配件聚合查询的行结果，供 Mapper 映射。 */
public class TopPartRow {

    private Long hardwareId;
    private String category;
    private String brand;
    private String model;
    private Long usedCount;

    public Long getHardwareId() { return hardwareId; }
    public void setHardwareId(Long hardwareId) { this.hardwareId = hardwareId; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getBrand() { return brand; }
    public void setBrand(String brand) { this.brand = brand; }
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
    public Long getUsedCount() { return usedCount; }
    public void setUsedCount(Long usedCount) { this.usedCount = usedCount; }
}
