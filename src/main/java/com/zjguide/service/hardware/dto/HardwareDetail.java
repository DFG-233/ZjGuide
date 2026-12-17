package com.zjguide.service.hardware.dto;

import com.zjguide.service.price.PriceStatus;

import java.math.BigDecimal;
import java.util.List;

/**
 * 硬件详情视图（H04）。
 *
 * @param id              硬件 ID
 * @param category        类目代码
 * @param categoryLabel   类目中文名
 * @param brand           品牌
 * @param model           型号
 * @param perfScore       类目内相对性能分，可能为 null
 * @param refPrice        参考价，可能为 null
 * @param status          1 在售 / 0 下架；下架型号仍可查看，页面需标「已下架」
 * @param params          参数表，按字段字典顺序，缺失值显示「未知」
 * @param compatTags      兼容标签，按字段字典顺序，只展示不判定
 * @param platforms       固定三个平台槽位：JD、TAOBAO、PDD
 * @param lowestPrice     当前可用最低价；三平台都不可用时为 null
 * @param lowestPlatform  最低价所在平台；无可用报价时为 null
 * @param lowestStatus    最低价状态；无可用报价时为 null
 */
public record HardwareDetail(
        Long id,
        String category,
        String categoryLabel,
        String brand,
        String model,
        Integer perfScore,
        BigDecimal refPrice,
        Integer status,
        List<SpecRow> params,
        List<SpecRow> compatTags,
        List<PlatformPriceRow> platforms,
        BigDecimal lowestPrice,
        String lowestPlatform,
        PriceStatus lowestStatus) {
}
