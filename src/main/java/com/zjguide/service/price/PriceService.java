package com.zjguide.service.price;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.config.PriceProperties;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.entity.Price;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.domain.mapper.PriceMapper;
import com.zjguide.service.price.dto.HardwarePriceView;
import com.zjguide.service.price.dto.PlatformPriceView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 平台报价快照读取与时效判定（P01）。
 *
 * <p>口径来源：FR-HW-05、FR-BD-02、FR-BD-03、NFR-04，详见《P01-报价快照与时效-计划书》第 2 节。</p>
 *
 * <p>两条不可动摇的规则：</p>
 * <ol>
 *   <li>三个平台槽位固定存在，缺报价就是「暂无报价」，不补 0、不拿参考价顶替平台价。</li>
 *   <li>过期判定逐平台进行：京东过期不影响淘宝，各自降级、各自标注来源。</li>
 * </ol>
 */
@Service
public class PriceService {

    /** 平台槽位的固定顺序，同时是并列最低价的取值优先级。 */
    private static final List<String> PLATFORM_ORDER = List.of("JD", "TAOBAO", "PDD");

    private final PriceMapper priceMapper;
    private final HardwareMapper hardwareMapper;
    private final PriceProperties priceProperties;

    public PriceService(PriceMapper priceMapper,
                        HardwareMapper hardwareMapper,
                        PriceProperties priceProperties) {
        this.priceMapper = priceMapper;
        this.hardwareMapper = hardwareMapper;
        this.priceProperties = priceProperties;
    }

    /**
     * 读取某型号的三平台报价视图。
     *
     * @throws BusinessException 硬件不存在时抛 {@code NOT_FOUND}
     */
    @Transactional(readOnly = true)
    public HardwarePriceView viewPrices(Long hardwareId) {
        Hardware hardware = hardwareMapper.selectById(hardwareId);
        if (hardware == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "硬件不存在");
        }
        Map<Long, Map<String, Price>> snapshots = latestSnapshotByPlatform(List.of(hardwareId));
        return buildHardwareView(hardware, snapshots.getOrDefault(hardwareId, Map.of()), LocalDateTime.now());
    }

    /**
     * 批量读取报价视图，供攒机一键算价使用，避免九槽位逐件请求。
     *
     * <p>批量语义容忍脏 ID：不存在的 ID 直接跳过，不抛异常；调用方需要严格校验时自行比对返回的 ID 集合。</p>
     */
    @Transactional(readOnly = true)
    public List<HardwarePriceView> viewPricesBatch(Collection<Long> hardwareIds) {
        if (hardwareIds == null || hardwareIds.isEmpty()) {
            return List.of();
        }
        List<Long> ids = hardwareIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, Hardware> byId = new LinkedHashMap<>();
        for (Hardware hardware : hardwareMapper.selectBatchIds(ids)) {
            byId.put(hardware.getId(), hardware);
        }
        Map<Long, Map<String, Price>> snapshots = latestSnapshotByPlatform(ids);
        LocalDateTime now = LocalDateTime.now();

        List<HardwarePriceView> result = new ArrayList<>(byId.size());
        for (Hardware hardware : byId.values()) {
            result.add(buildHardwareView(hardware, snapshots.getOrDefault(hardware.getId(), Map.of()), now));
        }
        return List.copyOf(result);
    }

    private HardwarePriceView buildHardwareView(Hardware hardware, Map<String, Price> latest, LocalDateTime now) {
        List<PlatformPriceView> views = new ArrayList<>(PLATFORM_ORDER.size());
        for (String platform : PLATFORM_ORDER) {
            views.add(buildPlatformView(platform, latest.get(platform), hardware.getRefPrice(), now));
        }

        PlatformPriceView lowest = null;
        for (PlatformPriceView view : views) {
            if (view.status() == PriceStatus.UNAVAILABLE || view.price() == null) {
                continue;
            }
            if (lowest == null || view.price().compareTo(lowest.price()) < 0) {
                lowest = view;
            }
        }

        return new HardwarePriceView(
                hardware.getId(),
                hardware.getCategory(),
                hardware.getBrand(),
                hardware.getModel(),
                hardware.getRefPrice(),
                List.copyOf(views),
                lowest == null ? null : lowest.price(),
                lowest == null ? null : lowest.platform(),
                lowest == null ? null : lowest.status());
    }

    /**
     * 追加一条报价快照。只插入，不更新历史行。
     *
     * @param fetchedAt 实际采集时间；传 null 时取当前时间
     * @return 已写入的快照（含计算出的 {@code expiresAt}）
     */
    @Transactional
    public Price recordSnapshot(Long hardwareId, String platform, BigDecimal amount,
                                String shop, String url, LocalDateTime fetchedAt) {
        if (!PLATFORM_ORDER.contains(platform)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "报价平台只允许 JD / TAOBAO / PDD");
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "报价必须大于 0");
        }
        if (hardwareMapper.selectById(hardwareId) == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "硬件不存在");
        }

        LocalDateTime actualFetchedAt = fetchedAt == null ? LocalDateTime.now() : fetchedAt;
        Price snapshot = new Price();
        snapshot.setHardwareId(hardwareId);
        snapshot.setPlatform(platform);
        snapshot.setPrice(amount);
        snapshot.setShop(shop);
        snapshot.setUrl(url);
        snapshot.setFetchedAt(actualFetchedAt);
        snapshot.setExpiresAt(actualFetchedAt.plusHours(priceProperties.getExpireHours()));
        priceMapper.insert(snapshot);
        return snapshot;
    }

    private Map<Long, Map<String, Price>> latestSnapshotByPlatform(Collection<Long> hardwareIds) {
        List<Price> rows = priceMapper.selectList(new LambdaQueryWrapper<Price>()
                .in(Price::getHardwareId, hardwareIds)
                .orderByDesc(Price::getFetchedAt)
                .orderByDesc(Price::getId));
        Map<Long, Map<String, Price>> latest = new HashMap<>();
        for (Price row : rows) {
            latest.computeIfAbsent(row.getHardwareId(), key -> new HashMap<>())
                    .putIfAbsent(row.getPlatform(), row);
        }
        return latest;
    }

    private PlatformPriceView buildPlatformView(String platform, Price snapshot,
                                                BigDecimal refPrice, LocalDateTime now) {
        if (snapshot == null) {
            return new PlatformPriceView(platform, PriceStatus.UNAVAILABLE,
                    null, null, null, null, null, "暂无报价");
        }
        boolean expired = snapshot.getExpiresAt() != null && now.isAfter(snapshot.getExpiresAt());
        if (!expired) {
            return new PlatformPriceView(platform, PriceStatus.FRESH,
                    snapshot.getPrice(), snapshot.getShop(), snapshot.getUrl(),
                    snapshot.getFetchedAt(), snapshot.getExpiresAt(), null);
        }
        if (refPrice != null) {
            return new PlatformPriceView(platform, PriceStatus.REFERENCE_PRICE,
                    refPrice, null, null,
                    snapshot.getFetchedAt(), snapshot.getExpiresAt(), "报价已过期，使用参考价");
        }
        return new PlatformPriceView(platform, PriceStatus.UNAVAILABLE,
                null, null, null,
                snapshot.getFetchedAt(), snapshot.getExpiresAt(), "报价已过期且无参考价");
    }
}
