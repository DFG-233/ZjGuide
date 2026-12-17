package com.zjguide.service.dto;

import jakarta.validation.Valid;

import java.util.List;

/**
 * 攒机实时试算入参（B02）。
 *
 * <p>只需槽位明细，不含标题/状态/share_code——试算不落库。
 * 允许空明细：一个槽位都没选时返回空结果，不报错。</p>
 *
 * @param items 槽位明细，1～9 条或为空
 */
public record BuildCheckRequest(@Valid List<@Valid BuildItemInput> items) {
}
