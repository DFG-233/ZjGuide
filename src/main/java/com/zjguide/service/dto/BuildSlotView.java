package com.zjguide.service.dto;

/**
 * 攒机页九槽位之一的展示模型（B01）。
 *
 * <p>类目代码与 {@code hardware.category}、{@code Slot.name()} 一致，供选件弹层按类目查询；
 * 顺序即页面展示顺序，沿用 {@code HardwareCategory} 的枚举顺序。</p>
 *
 * @param code     类目代码，如 {@code CPU}、{@code MONITOR}
 * @param label    中文名，如「处理器」「显示器」
 * @param optional 是否可标记「不需要」，仅显示器为 true
 */
public record BuildSlotView(String code, String label, boolean optional) {
}
