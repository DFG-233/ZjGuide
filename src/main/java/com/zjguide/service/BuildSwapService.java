package com.zjguide.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.engine.PricingService;
import com.zjguide.engine.Slot;
import com.zjguide.service.dto.BuildCheckResult;
import com.zjguide.service.dto.BuildItemInput;
import com.zjguide.service.dto.BuildSwapRequest;
import com.zjguide.service.dto.BuildSwapResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * B06 一键改配候选预览：只读、不落库。
 *
 * <p>同档位=同类目、在售、性能分在基准件 ±10 分内；价差走 P02 有效最低价，
 * 替换后总价与兼容结论走 B02 {@link BuildCheckService}，不重写计价或 C 规则。</p>
 */
@Service
public class BuildSwapService {

    private static final int PERF_BAND = 10;
    private static final int MAX_OPTIONS = 5;
    private static final int STATUS_ENABLED = 1;

    private final HardwareMapper hardwareMapper;
    private final PricingService pricingService;
    private final BuildCheckService buildCheckService;

    public BuildSwapService(HardwareMapper hardwareMapper,
                            PricingService pricingService,
                            BuildCheckService buildCheckService) {
        this.hardwareMapper = hardwareMapper;
        this.pricingService = pricingService;
        this.buildCheckService = buildCheckService;
    }

    @Transactional(readOnly = true)
    public BuildSwapResult options(BuildSwapRequest request) {
        if (request == null || request.items() == null || request.items().isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请先选择要改配的槽位");
        }
        Slot target = parseSlot(request.targetSlot());
        BuildItemInput current = request.items().stream()
                .filter(item -> item != null && item.category() != null
                        && target.name().equals(item.category().trim()))
                .findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.BAD_REQUEST, "目标槽位未选择硬件"));
        buildCheckService.check(request.items());

        Hardware base = hardwareMapper.selectById(current.hardwareId());
        if (base == null || base.getStatus() == null || base.getStatus() != STATUS_ENABLED) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "当前硬件不存在或已下架");
        }
        if (base.getPerfScore() == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "当前硬件缺少性能分，无法给出同档位替代件");
        }

        PricingService.PricedItem basePrice = pricingService.priceOf(base.getId());
        BuildSwapResult.BaseItem baseView = new BuildSwapResult.BaseItem(
                base.getId(), base.getCategory(), base.getBrand(), base.getModel(),
                base.getPerfScore(), basePrice.unitPrice(), basePrice.platform(), basePrice.status().name());

        Set<Long> usedIds = request.items().stream()
                .map(BuildItemInput::hardwareId).collect(Collectors.toSet());
        List<Hardware> candidates = hardwareMapper.selectList(new LambdaQueryWrapper<Hardware>()
                .eq(Hardware::getCategory, target.name())
                .eq(Hardware::getStatus, STATUS_ENABLED)
                .ne(Hardware::getId, base.getId())
                .between(Hardware::getPerfScore,
                        base.getPerfScore() - PERF_BAND, base.getPerfScore() + PERF_BAND));

        List<BuildSwapResult.SwapOption> options = new ArrayList<>();
        for (Hardware candidate : candidates) {
            if (usedIds.contains(candidate.getId()) || candidate.getPerfScore() == null) {
                continue;
            }
            PricingService.PricedItem candidatePrice = pricingService.priceOf(candidate.getId());
            BigDecimal priceDelta = priceDelta(basePrice, candidatePrice);
            int perfDelta = candidate.getPerfScore() - base.getPerfScore();
            BuildCheckResult checked = buildCheckService.check(replace(request.items(), target, candidate.getId()));
            options.add(new BuildSwapResult.SwapOption(
                    candidate.getId(), candidate.getCategory(), candidate.getBrand(), candidate.getModel(),
                    candidate.getPerfScore(), perfDelta, perfDeltaText(perfDelta),
                    candidatePrice.unitPrice(), candidatePrice.platform(), candidatePrice.status().name(),
                    priceDelta, priceDeltaText(priceDelta),
                    checked.totalPrice(), checked.complete(),
                    checked.hasBlock(), checked.blockCount(), checked.warnCount()));
        }

        options.sort(Comparator
                .comparingInt((BuildSwapResult.SwapOption option) -> Math.abs(option.perfDelta()))
                .thenComparing(option -> option.priceDelta() == null
                        ? BigDecimal.valueOf(Long.MAX_VALUE) : option.priceDelta().abs())
                .thenComparing(BuildSwapResult.SwapOption::hardwareId));
        if (options.size() > MAX_OPTIONS) {
            options = new ArrayList<>(options.subList(0, MAX_OPTIONS));
        }
        return new BuildSwapResult(baseView, List.copyOf(options));
    }

    private Slot parseSlot(String value) {
        if (value == null || value.isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "targetSlot 不能为空");
        }
        try {
            return Slot.valueOf(value.trim());
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "槽位不合法：" + value);
        }
    }

    private List<BuildItemInput> replace(List<BuildItemInput> items, Slot target, Long hardwareId) {
        return items.stream()
                .map(item -> target.name().equals(item.category().trim())
                        ? new BuildItemInput(hardwareId, item.category(), item.qty())
                        : item)
                .toList();
    }

    private BigDecimal priceDelta(PricingService.PricedItem base, PricingService.PricedItem candidate) {
        if (base.unitPrice() == null || candidate.unitPrice() == null) {
            return null;
        }
        return candidate.unitPrice().subtract(base.unitPrice()).setScale(2, RoundingMode.HALF_UP);
    }

    private String priceDeltaText(BigDecimal delta) {
        if (delta == null) {
            return "暂无报价";
        }
        int cmp = delta.compareTo(BigDecimal.ZERO);
        if (cmp == 0) {
            return "价差持平";
        }
        return (cmp > 0 ? "+" : "-") + "¥" + delta.abs().setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private String perfDeltaText(int delta) {
        if (delta == 0) {
            return "性能持平";
        }
        return (delta > 0 ? "+" : "") + delta;
    }
}
