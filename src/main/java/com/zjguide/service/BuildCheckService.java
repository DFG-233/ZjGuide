package com.zjguide.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.engine.CompatEngine;
import com.zjguide.engine.CompatLevel;
import com.zjguide.engine.CompatResult;
import com.zjguide.engine.PricingService;
import com.zjguide.engine.Slot;
import com.zjguide.service.dto.BuildCheckResult;
import com.zjguide.service.dto.BuildItemInput;
import com.zjguide.service.price.dto.QuoteLine;
import com.zjguide.service.price.dto.QuoteResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 攒机实时试算（B02）：按槽位明细返回总价与 block/warn 结果，只读不落库。
 *
 * <p>计价一律走 {@link PricingService}（P02），兼容判定一律走 {@link CompatEngine}（C 规则），
 * 与 B03 保存、AI 推荐共用同一口径，本类不重复实现计价或规则。</p>
 *
 * <p>与 B03 保存的关键差异：试算阶段缺价不报错（标记 {@code complete=false} 仍是 200），
 * block/warn 全部返回给前端展示；真正的强制校验在保存时由 {@link BuildService} 完成。</p>
 */
@Service
public class BuildCheckService {

    private static final int STATUS_ENABLED = 1;
    private static final int MAX_ITEMS = 9;

    private final HardwareMapper hardwareMapper;
    private final PricingService pricingService;
    private final CompatEngine compatEngine;

    public BuildCheckService(HardwareMapper hardwareMapper,
                             PricingService pricingService,
                             CompatEngine compatEngine) {
        this.hardwareMapper = hardwareMapper;
        this.pricingService = pricingService;
        this.compatEngine = compatEngine;
    }

    @Transactional(readOnly = true)
    public BuildCheckResult check(List<BuildItemInput> inputs) {
        if (inputs == null || inputs.isEmpty()) {
            return emptyResult();
        }
        if (inputs.size() > MAX_ITEMS) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "明细最多 9 条");
        }

        Set<String> categories = new HashSet<>();
        Set<Long> hardwareIds = new HashSet<>();
        EnumMap<Slot, Integer> quantities = new EnumMap<>(Slot.class);
        for (BuildItemInput item : inputs) {
            if (item == null || item.hardwareId() == null || item.category() == null) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "明细字段不能为空");
            }
            if (item.qty() == null || item.qty() <= 0) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "数量必须大于 0");
            }
            Slot slot;
            try {
                slot = Slot.valueOf(item.category().trim());
            } catch (IllegalArgumentException ex) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "槽位不合法：" + item.category());
            }
            if (!categories.add(slot.name())) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "同一槽位只能选一件：" + slot.name());
            }
            if (!hardwareIds.add(item.hardwareId())) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "同一硬件不能重复选择：" + item.hardwareId());
            }
            quantities.put(slot, item.qty());
        }

        Map<Long, Hardware> hardwareById = hardwareMapper.selectBatchIds(hardwareIds).stream()
                .collect(Collectors.toMap(Hardware::getId, Function.identity()));

        EnumMap<Slot, Hardware> selected = new EnumMap<>(Slot.class);
        List<QuoteLine> quoteLines = new ArrayList<>(inputs.size());
        for (BuildItemInput item : inputs) {
            Hardware hardware = hardwareById.get(item.hardwareId());
            if (hardware == null) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "硬件不存在：" + item.hardwareId());
            }
            if (hardware.getStatus() == null || hardware.getStatus() != STATUS_ENABLED) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "硬件已下架：" + item.hardwareId());
            }
            Slot slot = Slot.valueOf(item.category().trim());
            if (!slot.name().equals(hardware.getCategory())) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        "槽位与硬件类目不一致：" + item.category());
            }
            selected.put(slot, hardware);
            quoteLines.add(new QuoteLine(item.hardwareId(), item.qty()));
        }

        QuoteResult quote = pricingService.quote(quoteLines);
        List<CompatResult> compatResults = compatEngine.check(selected, quantities);
        long blockCount = compatResults.stream()
                .filter(r -> r.level() == CompatLevel.BLOCK).count();
        long warnCount = compatResults.stream()
                .filter(r -> r.level() == CompatLevel.WARN).count();

        return new BuildCheckResult(
                quote.items(),
                quote.totalPrice(),
                quote.complete(),
                quote.unavailableCount(),
                quote.referencePriceCount(),
                compatResults,
                blockCount > 0,
                (int) blockCount,
                (int) warnCount);
    }

    private BuildCheckResult emptyResult() {
        return new BuildCheckResult(List.of(), BigDecimal.ZERO.setScale(2),
                true, 0, 0, List.of(), false, 0, 0);
    }
}
