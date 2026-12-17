package com.zjguide.service.hardware.dto;

import java.util.List;

/**
 * 硬件列表分页结果。
 *
 * @param items        当前页数据；页码超出末页时为空列表，但 total 仍如实返回
 * @param total        筛选后的总条数（不是全库条数）
 * @param page         当前页码，从 1 开始
 * @param size         每页条数，已按默认 12、上限 50 归一
 * @param totalPages   总页数，total 为 0 时为 0
 * @param brandOptions 当前类目的在售品牌，供筛选栏渲染；不受已选品牌与价格区间影响
 */
public record HardwarePageResult(
        List<HardwareListItem> items,
        int total,
        int page,
        int size,
        int totalPages,
        List<String> brandOptions) {
}
