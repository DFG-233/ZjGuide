package com.zjguide.service.price.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 后台单条报价录入请求（P03，FR-AD-05）。
 *
 * @param hardwareId 硬件 ID，必填且必须存在
 * @param platform   JD / TAOBAO / PDD，忽略大小写
 * @param price      报价金额，必须大于 0
 * @param shop       店铺名，可空，≤120 字
 * @param url        商品链接，可空，≤500 字
 * @param fetchedAt  采集时间，可空取当前时间；不允许晚于当前时间
 */
public record PriceRecordRequest(
        Long hardwareId,
        String platform,
        BigDecimal price,
        String shop,
        String url,
        LocalDateTime fetchedAt) {
}
