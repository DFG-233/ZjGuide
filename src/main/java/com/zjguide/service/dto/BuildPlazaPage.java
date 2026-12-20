package com.zjguide.service.dto;

import java.util.List;

/**
 * B07 方案广场分页结果。
 *
 * @param items      当前页方案摘要
 * @param total      符合条件的总数
 * @param page       当前页
 * @param size       每页条数
 * @param totalPages 总页数
 */
public record BuildPlazaPage(List<BuildSummary> items, int total, int page, int size, int totalPages) {
}
