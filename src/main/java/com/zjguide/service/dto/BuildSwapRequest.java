package com.zjguide.service.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

import java.util.List;

/**
 * B06 一键改配候选入参。
 *
 * <p>只传当前攒机页的槽位明细与目标槽位，不落库、不含标题/状态/share_code。</p>
 *
 * @param items      当前已选槽位明细，1～9 条
 * @param targetSlot 要改配的槽位，必须是 {@code Slot.name()}
 */
public record BuildSwapRequest(
        @Valid List<@Valid BuildItemInput> items,
        @NotBlank(message = "targetSlot 不能为空") String targetSlot) {
}
