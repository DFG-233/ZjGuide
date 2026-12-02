package com.zjguide.engine;

/**
 * 九个槽位类目。与需求 5.2 的九槽位一一对应。
 */
public enum Slot {
    CPU("CPU"),
    MOTHERBOARD("主板"),
    RAM("内存"),
    GPU("显卡"),
    SSD("硬盘"),
    PSU("电源"),
    CASE("机箱"),
    COOLER("散热器"),
    MONITOR("显示器");

    private final String label;

    Slot(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
