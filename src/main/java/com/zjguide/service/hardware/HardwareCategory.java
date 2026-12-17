package com.zjguide.service.hardware;

import java.util.Arrays;
import java.util.Optional;

/**
 * 硬件九类目。
 *
 * <p>枚举顺序即首页与筛选栏的展示顺序，不要按字母重排。
 * 类目代码与 {@code hardware.category} 列、字段字典 §2 的取值一致。</p>
 */
public enum HardwareCategory {

    CPU("处理器"),
    MOTHERBOARD("主板"),
    RAM("内存"),
    GPU("显卡"),
    SSD("固态硬盘"),
    PSU("电源"),
    CASE("机箱"),
    COOLER("散热器"),
    MONITOR("显示器");

    private final String label;

    HardwareCategory(String label) {
        this.label = label;
    }

    /** 类目代码，与数据库取值一致。 */
    public String code() {
        return name();
    }

    /** 中文名，仅用于展示。 */
    public String label() {
        return label;
    }

    /** 按代码解析，忽略大小写与首尾空格；未知代码返回空。 */
    public static Optional<HardwareCategory> of(String code) {
        if (code == null || code.isBlank()) {
            return Optional.empty();
        }
        String normalized = code.trim().toUpperCase();
        return Arrays.stream(values())
                .filter(category -> category.name().equals(normalized))
                .findFirst();
    }
}
