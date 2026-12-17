package com.zjguide.service.price.dto;

import com.zjguide.service.price.PriceStatus;

import java.math.BigDecimal;
import java.util.List;

/**
 * 某型号的三平台报价视图。
 *
 * @param hardwareId    硬件 ID
 * @param category      九个槽位类目之一，供攒机与计价直接定位槽位
 * @param brand         品牌
 * @param model         型号
 * @param refPrice      硬件参考价，可能为 null
 * @param platforms     固定三个槽位：JD、TAOBAO、PDD
 * @param lowestPrice   当前可用价格中的最低值；三平台都不可用时为 null
 * @param lowestPlatform 最低价所在平台；无可用报价时为 null
 * @param lowestStatus  最低价的状态（FRESH 或 REFERENCE_PRICE）；无可用报价时为 null
 */
public record HardwarePriceView(
        Long hardwareId,
        String category,
        String brand,
        String model,
        BigDecimal refPrice,
        List<PlatformPriceView> platforms,
        BigDecimal lowestPrice,
        String lowestPlatform,
        PriceStatus lowestStatus) {
}
