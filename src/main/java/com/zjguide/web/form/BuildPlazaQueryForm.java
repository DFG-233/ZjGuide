package com.zjguide.web.form;

import java.math.BigDecimal;

/**
 * B07 方案广场查询参数。
 *
 * @param source   空=全部；MANUAL / AI
 * @param minPrice 最低总价（含边界）
 * @param maxPrice 最高总价（含边界）
 * @param page     页码，从 1 开始
 * @param size     每页条数，1～50
 */
public record BuildPlazaQueryForm(String source, BigDecimal minPrice, BigDecimal maxPrice,
                                  Integer page, Integer size) {
}
