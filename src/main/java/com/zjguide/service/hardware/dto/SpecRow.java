package com.zjguide.service.hardware.dto;

/**
 * 详情页的一行参数或兼容标签。
 *
 * @param label 中文名；字典里没有的键直接用原键名
 * @param value 已带单位的展示值；缺失时为「未知」
 */
public record SpecRow(String label, String value) {
}
