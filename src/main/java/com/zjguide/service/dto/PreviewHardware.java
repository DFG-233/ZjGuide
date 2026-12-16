package com.zjguide.service.dto;

import com.zjguide.domain.entity.Hardware;

/**
 * 试算入参中的单件硬件。只携带判定所需字段，不需要 id/品牌/型号。
 *
 * @param category    类目，仅作展示与校验参考
 * @param compatTags  兼容标签 JSON 字符串
 * @param perfScore   类目内相对性能分，可空
 */
public record PreviewHardware(String category, String compatTags, Integer perfScore) {

    public Hardware toHardware() {
        Hardware hardware = new Hardware();
        hardware.setCategory(category);
        hardware.setCompatTags(compatTags);
        hardware.setPerfScore(perfScore);
        return hardware;
    }
}
