package com.zjguide.service.ai;

/**
 * 装机用途。
 *
 * <p>A02 的模型解析结果必须映射到这些枚举值之一，避免自由文本导致的歧义。</p>
 */
public enum Purpose {
    /** 办公、上网、文档处理 */
    OFFICE("办公"),
    /** 游戏 */
    GAMING("游戏"),
    /** 视频剪辑、渲染、设计 */
    EDITING("剪辑"),
    /** 未明确或通用用途 */
    GENERAL("通用");

    private final String label;

    Purpose(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** 从中文标签反查，未知返回 GENERAL。 */
    public static Purpose fromLabel(String label) {
        if (label == null) {
            return GENERAL;
        }
        for (Purpose p : values()) {
            if (p.label.equals(label) || p.name().equalsIgnoreCase(label.trim())) {
                return p;
            }
        }
        return GENERAL;
    }
}
