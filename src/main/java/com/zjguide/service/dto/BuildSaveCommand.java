package com.zjguide.service.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * B03 保存/编辑方案入参。
 *
 * @param title   方案标题
 * @param source  MANUAL / AI，空按 MANUAL；PRESET 由 B05 单独处理
 * @param status  0 草稿 / 1 公开，空按 0；2 下架不由本接口写入
 * @param items   槽位明细
 */
public record BuildSaveCommand(
        @NotBlank(message = "标题不能为空")
        @Size(max = 120, message = "标题不能超过 120 字符") String title,
        String source,
        @Min(value = 0, message = "status 只能是 0 或 1")
        @Max(value = 1, message = "status 只能是 0 或 1") Integer status,
        @NotEmpty(message = "至少选择一件硬件")
        @Valid List<BuildItemInput> items) {
}
