package com.zjguide.service.inspection;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zjguide.common.BusinessException;
import com.zjguide.domain.entity.Build;
import com.zjguide.domain.entity.BuildItem;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.entity.Price;
import com.zjguide.domain.mapper.BuildItemMapper;
import com.zjguide.domain.mapper.BuildMapper;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.domain.mapper.InspectionMapper;
import com.zjguide.domain.mapper.PriceMapper;
import com.zjguide.engine.CompatLevel;
import com.zjguide.service.BuildCheckService;
import com.zjguide.service.dto.BuildCheckResult;
import com.zjguide.service.dto.BuildItemInput;
import com.zjguide.service.inspection.dto.InspectionReport;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 数据巡检（X03 / FR-AD-10）：孤儿引用、过期报价、异常价格、不可攒机组合。
 *
 * <p>口径来源：《X03-数据巡检-计划书》第 3 节。三条不可动摇的规则：</p>
 * <ol>
 *   <li>只读：不修复、不下架、不删数据，报告由管理员自己判断。</li>
 *   <li>过期报价是常态（有效期 6 小时），只作信息展示，不参与健康判定。</li>
 *   <li>兼容判定一律复用丙线 {@link BuildCheckService}（内含 P02 计价与 C 规则），本类不重写规则。</li>
 * </ol>
 */
@Service
public class DataInspectionService {

    /** 过期报价样本上限，避免报告过长。 */
    private static final int EXPIRED_SAMPLE_LIMIT = 10;
    /** 异常价格明细上限。 */
    private static final int ABNORMAL_LIMIT = 50;
    /** 阻断方案明细上限。 */
    private static final int BLOCKED_LIMIT = 50;
    /** 异常价格阈值：偏离参考价超过 ±50% 才上报，正好 ±50% 不报。 */
    public static final int ABNORMAL_THRESHOLD_PERCENT = 50;

    private static final Map<String, String> PLATFORM_LABELS = Map.of(
            "JD", "京东",
            "TAOBAO", "淘宝",
            "PDD", "拼多多");

    private final PriceMapper priceMapper;
    private final HardwareMapper hardwareMapper;
    private final BuildMapper buildMapper;
    private final BuildItemMapper buildItemMapper;
    private final InspectionMapper inspectionMapper;
    private final BuildCheckService buildCheckService;

    public DataInspectionService(PriceMapper priceMapper,
                                 HardwareMapper hardwareMapper,
                                 BuildMapper buildMapper,
                                 BuildItemMapper buildItemMapper,
                                 InspectionMapper inspectionMapper,
                                 BuildCheckService buildCheckService) {
        this.priceMapper = priceMapper;
        this.hardwareMapper = hardwareMapper;
        this.buildMapper = buildMapper;
        this.buildItemMapper = buildItemMapper;
        this.inspectionMapper = inspectionMapper;
        this.buildCheckService = buildCheckService;
    }

    /** 执行一次全量巡检。 */
    @Transactional(readOnly = true)
    public InspectionReport inspect() {
        LocalDateTime now = LocalDateTime.now();
        List<Price> prices = priceMapper.selectList(new LambdaQueryWrapper<Price>()
                .orderByDesc(Price::getFetchedAt)
                .orderByDesc(Price::getId));
        Map<Long, Hardware> hardwareById = loadHardware(prices);

        List<InspectionReport.OrphanRef> orphanRefs = inspectOrphans();
        int orphanTotal = orphanRefs.stream().mapToInt(InspectionReport.OrphanRef::count).sum();

        InspectionReport.ExpiredPrices expired = inspectExpired(prices, hardwareById, now);
        List<InspectionReport.AbnormalPrice> abnormal = inspectAbnormal(prices, hardwareById);

        List<Build> builds = buildMapper.selectList(new LambdaQueryWrapper<Build>()
                .orderByAsc(Build::getId));
        Map<Long, List<BuildItemInput>> itemsByBuild = loadBuildItems();
        List<InspectionReport.BlockedBuild> blocked = new ArrayList<>();
        int blockedCount = 0;
        for (Build build : builds) {
            List<String> messages = checkBuild(itemsByBuild.getOrDefault(build.getId(), List.of()));
            if (messages.isEmpty()) {
                continue;
            }
            blockedCount++;
            if (blocked.size() < BLOCKED_LIMIT) {
                blocked.add(new InspectionReport.BlockedBuild(
                        build.getId(), build.getTitle(), build.getSource(), messages));
            }
        }

        return new InspectionReport(
                now,
                prices.size(),
                orphanTotal,
                orphanRefs,
                expired,
                ABNORMAL_THRESHOLD_PERCENT,
                abnormal.size(),
                abnormal,
                builds.size(),
                blockedCount,
                List.copyOf(blocked),
                orphanTotal == 0 && abnormal.isEmpty() && blockedCount == 0);
    }

    private List<InspectionReport.OrphanRef> inspectOrphans() {
        return List.of(
                new InspectionReport.OrphanRef("price.hardware_id", "报价 → 型号",
                        inspectionMapper.countOrphanPrices()),
                new InspectionReport.OrphanRef("hardware_alias.hardware_id", "别名 → 型号",
                        inspectionMapper.countOrphanAliases()),
                new InspectionReport.OrphanRef("build_item.build_id", "方案明细 → 方案",
                        inspectionMapper.countOrphanBuildItems()),
                new InspectionReport.OrphanRef("build_item.hardware_id", "方案明细 → 型号",
                        inspectionMapper.countOrphanBuildItemHardware()),
                new InspectionReport.OrphanRef("favorite.build_id", "收藏 → 方案",
                        inspectionMapper.countOrphanFavorites()));
    }

    /** 过期报价：全量计数 + 最近过期的少量样本，只作信息展示。 */
    private InspectionReport.ExpiredPrices inspectExpired(List<Price> prices,
                                                          Map<Long, Hardware> hardwareById,
                                                          LocalDateTime now) {
        List<Price> expired = prices.stream()
                .filter(row -> row.getExpiresAt() != null && row.getExpiresAt().isBefore(now))
                .sorted((a, b) -> b.getExpiresAt().compareTo(a.getExpiresAt()))
                .toList();
        int hardwareCount = (int) expired.stream()
                .map(Price::getHardwareId)
                .distinct()
                .count();

        List<InspectionReport.ExpiredPrice> samples = new ArrayList<>();
        for (Price row : expired) {
            if (samples.size() >= EXPIRED_SAMPLE_LIMIT) {
                break;
            }
            Hardware hardware = hardwareById.get(row.getHardwareId());
            samples.add(new InspectionReport.ExpiredPrice(
                    row.getHardwareId(),
                    hardware == null ? null : hardware.getBrand(),
                    hardware == null ? null : hardware.getModel(),
                    row.getPlatform(),
                    PLATFORM_LABELS.getOrDefault(row.getPlatform(), row.getPlatform()),
                    row.getPrice(),
                    row.getFetchedAt(),
                    row.getExpiresAt()));
        }
        return new InspectionReport.ExpiredPrices(expired.size(), hardwareCount, List.copyOf(samples));
    }

    /**
     * 异常价格：每个「型号 + 平台」只取最新快照，与参考价比偏离度。
     *
     * <p>没有参考价的型号直接跳过——没有基准就没有「异常」可言，不能用别的价格替代。</p>
     */
    private List<InspectionReport.AbnormalPrice> inspectAbnormal(List<Price> prices,
                                                                 Map<Long, Hardware> hardwareById) {
        Map<String, Price> latest = new LinkedHashMap<>();
        for (Price row : prices) {
            latest.putIfAbsent(row.getHardwareId() + "|" + row.getPlatform(), row);
        }

        BigDecimal threshold = BigDecimal.valueOf(ABNORMAL_THRESHOLD_PERCENT);
        List<InspectionReport.AbnormalPrice> result = new ArrayList<>();
        for (Price row : latest.values()) {
            Hardware hardware = hardwareById.get(row.getHardwareId());
            BigDecimal refPrice = hardware == null ? null : hardware.getRefPrice();
            if (hardware == null || refPrice == null || refPrice.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            BigDecimal deviation = row.getPrice().subtract(refPrice)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(refPrice, 1, RoundingMode.HALF_UP);
            if (deviation.abs().compareTo(threshold) <= 0) {
                continue;
            }
            result.add(new InspectionReport.AbnormalPrice(
                    row.getHardwareId(),
                    hardware.getBrand(),
                    hardware.getModel(),
                    row.getPlatform(),
                    PLATFORM_LABELS.getOrDefault(row.getPlatform(), row.getPlatform()),
                    row.getPrice(),
                    refPrice,
                    deviation,
                    row.getFetchedAt()));
        }

        result.sort((a, b) -> b.deviationPercent().abs().compareTo(a.deviationPercent().abs()));
        return result.size() > ABNORMAL_LIMIT
                ? List.copyOf(result.subList(0, ABNORMAL_LIMIT))
                : List.copyOf(result);
    }

    private Map<Long, Hardware> loadHardware(List<Price> prices) {
        List<Long> ids = prices.stream()
                .map(Price::getHardwareId)
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, Hardware> byId = new HashMap<>();
        for (Hardware hardware : hardwareMapper.selectBatchIds(ids)) {
            byId.put(hardware.getId(), hardware);
        }
        return byId;
    }

    private Map<Long, List<BuildItemInput>> loadBuildItems() {
        return buildItemMapper.selectList(new LambdaQueryWrapper<BuildItem>()
                        .orderByAsc(BuildItem::getId))
                .stream()
                .collect(Collectors.groupingBy(
                        BuildItem::getBuildId,
                        LinkedHashMap::new,
                        Collectors.mapping(
                                row -> new BuildItemInput(row.getHardwareId(), row.getCategory(), row.getQty()),
                                Collectors.toList())));
    }

    /**
     * 用 B02 试算判定一套方案；返回空列表表示通过。
     *
     * <p>「下架硬件 / 硬件不存在 / 槽位不匹配」会让试算抛异常，巡检不能因此中断，
     * 统一记成「数据不合法」并保留原始提示。</p>
     */
    private List<String> checkBuild(List<BuildItemInput> inputs) {
        if (inputs.isEmpty()) {
            return List.of("方案明细为空");
        }
        BuildCheckResult checked;
        try {
            checked = buildCheckService.check(inputs);
        } catch (BusinessException ex) {
            String message = ex.getMessage() == null ? "方案数据不合法" : ex.getMessage();
            return List.of("数据不合法：" + message);
        }
        return checked.compatResults().stream()
                .filter(result -> result.level() == CompatLevel.BLOCK)
                .map(result -> result.ruleCode() + "：" + result.message())
                .toList();
    }
}
