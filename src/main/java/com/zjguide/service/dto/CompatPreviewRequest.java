package com.zjguide.service.dto;

import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.engine.Slot;

import java.util.EnumMap;
import java.util.Map;

/**
 * 规则试算入参：一组按槽位组织的配件，以及可选的数量。
 *
 * <p>{@code selected} 的键必须是 {@link Slot} 枚举名（大小写敏感），
 * 未知槽位在转换阶段即拒绝，避免静默丢弃配件导致试算结果失真。</p>
 *
 * @param selected   槽位到硬件的映射
 * @param quantities 槽位到数量的映射，可空（缺省按 1 处理）
 */
public record CompatPreviewRequest(Map<String, PreviewHardware> selected,
                                   Map<String, Integer> quantities) {

    public Map<Slot, Hardware> toSelected() {
        Map<Slot, Hardware> result = new EnumMap<>(Slot.class);
        if (selected == null) {
            return result;
        }
        for (Map.Entry<String, PreviewHardware> entry : selected.entrySet()) {
            result.put(parseSlot(entry.getKey()), entry.getValue() == null ? null : entry.getValue().toHardware());
        }
        return result;
    }

    public Map<Slot, Integer> toQuantities() {
        Map<Slot, Integer> result = new EnumMap<>(Slot.class);
        if (quantities == null) {
            return result;
        }
        for (Map.Entry<String, Integer> entry : quantities.entrySet()) {
            result.put(parseSlot(entry.getKey()), entry.getValue());
        }
        return result;
    }

    private Slot parseSlot(String raw) {
        if (raw == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "槽位名称不能为空");
        }
        try {
            return Slot.valueOf(raw.trim());
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "未知槽位：" + raw);
        }
    }
}
