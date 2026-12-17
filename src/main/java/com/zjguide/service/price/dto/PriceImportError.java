package com.zjguide.service.price.dto;

/**
 * CSV 导入的一行失败明细（P03）。
 *
 * @param line    CSV 物理行号，表头为第 1 行，便于直接打开文件定位
 * @param reason  失败原因，面向管理员可读
 * @param raw     该行原文，过长会截断
 */
public record PriceImportError(int line, String reason, String raw) {
}
