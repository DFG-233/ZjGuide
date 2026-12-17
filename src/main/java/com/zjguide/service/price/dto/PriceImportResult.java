package com.zjguide.service.price.dto;

import java.util.List;

/**
 * CSV 导入汇总（P03，FR-AD-05 验收「逐行校验、脏行跳过并汇总报错」）。
 *
 * @param total   数据行数，不含表头与空行
 * @param success 成功写入的快照行数
 * @param failed  被跳过的脏行数，等于 {@code errors.size()}
 * @param errors  脏行明细
 */
public record PriceImportResult(int total, int success, int failed, List<PriceImportError> errors) {
}
