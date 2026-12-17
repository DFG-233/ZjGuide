package com.zjguide.service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

/**
 * B03 方案明细入参。
 *
 * @param hardwareId 硬件主键，价格由 P02 现算，不接受客户端传入
 * @param category   槽位，必须是 {@code Slot.name()}
 * @param qty        数量，大于 0
 */
public record BuildItemInput(
        @NotNull(message = "hardwareId 不能为空") Long hardwareId,
        @NotBlank(message = "category 不能为空")
        @Pattern(regexp = "CPU|MOTHERBOARD|RAM|GPU|SSD|PSU|CASE|COOLER|MONITOR", message = "槽位不合法")
        String category,
        @NotNull(message = "qty 不能为空")
        @Positive(message = "数量必须大于 0") Integer qty) {
}
