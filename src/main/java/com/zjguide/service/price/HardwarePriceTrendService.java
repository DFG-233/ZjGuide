package com.zjguide.service.price;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.entity.Price;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.domain.mapper.PriceMapper;
import com.zjguide.service.price.dto.PlatformTrend;
import com.zjguide.service.price.dto.PriceTrend;
import com.zjguide.service.price.dto.TrendPoint;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 型号历史价格趋势（P05，FR-HW-07）。
 *
 * <p>口径来源：《P05-价格趋势-计划书》第 3 节。三条不可动摇的规则：</p>
 * <ol>
 *   <li>趋势点只来自 {@code price} 表的采集快照，绝不用 {@code ref_price} 补点，缺数据就显示空态。</li>
 *   <li>过期快照仍是历史点（它确实是当时采集到的价格），但不代表当前可成交价。</li>
 *   <li>横轴时间与纵轴价格由所有平台共享，避免各平台各自缩放把波动拉平。</li>
 * </ol>
 */
@Service
public class HardwarePriceTrendService {

    /** 默认时间窗，天。 */
    public static final int DEFAULT_DAYS = 30;
    /** 时间窗上限，天。 */
    public static final int MAX_DAYS = 365;

    /** 平台槽位的固定顺序，与 P01 一致。 */
    private static final List<String> PLATFORM_ORDER = List.of("JD", "TAOBAO", "PDD");

    private static final Map<String, String> PLATFORM_LABELS = Map.of(
            "JD", "京东",
            "TAOBAO", "淘宝",
            "PDD", "拼多多");

    /** 线条配色只做区分，不宣称是平台品牌色。 */
    private static final Map<String, String> PLATFORM_COLORS = Map.of(
            "JD", "#0d6efd",
            "TAOBAO", "#fd7e14",
            "PDD", "#d63384");

    private static final String FLAT_Y = "50.0";

    private final PriceMapper priceMapper;
    private final HardwareMapper hardwareMapper;

    public HardwarePriceTrendService(PriceMapper priceMapper, HardwareMapper hardwareMapper) {
        this.priceMapper = priceMapper;
        this.hardwareMapper = hardwareMapper;
    }

    /**
     * 读取型号在时间窗内的历史价格趋势。
     *
     * @param days 时间窗天数，传 null 取 {@value #DEFAULT_DAYS}；越界抛 {@code BAD_REQUEST}
     * @throws BusinessException 型号不存在抛 {@code NOT_FOUND}，时间窗非法抛 {@code BAD_REQUEST}
     */
    @Transactional(readOnly = true)
    public PriceTrend trend(Long hardwareId, Integer days) {
        Hardware hardware = hardwareId == null ? null : hardwareMapper.selectById(hardwareId);
        if (hardware == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "硬件不存在");
        }
        int window = normalizeDays(days);

        List<Price> rows = priceMapper.selectList(new LambdaQueryWrapper<Price>()
                .eq(Price::getHardwareId, hardwareId)
                .ge(Price::getFetchedAt, LocalDateTime.now().minusDays(window))
                .orderByAsc(Price::getFetchedAt)
                .orderByAsc(Price::getId));
        if (rows.isEmpty()) {
            return new PriceTrend(hardware.getId(), window, false, null, null, null, null, List.of());
        }

        LocalDateTime startAt = rows.get(0).getFetchedAt();
        LocalDateTime endAt = rows.get(rows.size() - 1).getFetchedAt();
        BigDecimal minPrice = rows.get(0).getPrice();
        BigDecimal maxPrice = minPrice;
        for (Price row : rows) {
            minPrice = row.getPrice().min(minPrice);
            maxPrice = row.getPrice().max(maxPrice);
        }

        List<PlatformTrend> series = new ArrayList<>(PLATFORM_ORDER.size());
        for (String platform : PLATFORM_ORDER) {
            List<Price> platformRows = rows.stream()
                    .filter(row -> platform.equals(row.getPlatform()))
                    .toList();
            if (!platformRows.isEmpty()) {
                series.add(buildSeries(platform, platformRows, minPrice, maxPrice, startAt, endAt));
            }
        }
        return new PriceTrend(hardware.getId(), window, true, minPrice, maxPrice, startAt, endAt,
                List.copyOf(series));
    }

    private int normalizeDays(Integer days) {
        if (days == null) {
            return DEFAULT_DAYS;
        }
        if (days < 1 || days > MAX_DAYS) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "days 只允许 1–365");
        }
        return days;
    }

    /**
     * 把请求里的原始 {@code days} 文本转换成天数。
     *
     * <p>用文本入参而不是让 Spring 直接绑 Integer：类型转换失败在全局异常处理里没有对应分支，
     * 会变成 500；这里统一按 400 拒绝，接口与页面行为一致。</p>
     *
     * @return 空文本返回 null（交给默认值），非数字抛 {@code BAD_REQUEST}
     */
    public static Integer parseDays(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Integer.valueOf(raw.trim());
        } catch (NumberFormatException ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "days 只允许 1–365");
        }
    }

    private PlatformTrend buildSeries(String platform, List<Price> rows, BigDecimal minPrice,
                                      BigDecimal maxPrice, LocalDateTime startAt, LocalDateTime endAt) {
        List<TrendPoint> points = new ArrayList<>(rows.size());
        BigDecimal lowest = rows.get(0).getPrice();
        BigDecimal highest = lowest;
        for (Price row : rows) {
            lowest = row.getPrice().min(lowest);
            highest = row.getPrice().max(highest);
            points.add(new TrendPoint(
                    row.getFetchedAt(),
                    row.getPrice(),
                    xPercent(row.getFetchedAt(), startAt, endAt),
                    yPercent(row.getPrice(), minPrice, maxPrice)));
        }

        String polyline;
        if (points.size() == 1) {
            // 只有一条快照时画两端等高的水平线；页面会注明「无法反映波动」，不让它看起来像「价格稳定」。
            String y = points.get(0).y();
            polyline = "0.0," + y + " 100.0," + y;
        } else {
            StringBuilder builder = new StringBuilder(points.size() * 12);
            for (TrendPoint point : points) {
                if (builder.length() > 0) {
                    builder.append(' ');
                }
                builder.append(point.x()).append(',').append(point.y());
            }
            polyline = builder.toString();
        }

        return new PlatformTrend(
                platform,
                PLATFORM_LABELS.getOrDefault(platform, platform),
                PLATFORM_COLORS.getOrDefault(platform, "#6c757d"),
                points.size(),
                points.get(points.size() - 1).price(),
                lowest,
                highest,
                polyline,
                List.copyOf(points));
    }

    /** 横轴：所有平台共用最早/最近采集时间，单点或时间跨度为 0 时居中。 */
    private String xPercent(LocalDateTime fetchedAt, LocalDateTime startAt, LocalDateTime endAt) {
        long total = Duration.between(startAt, endAt).toMillis();
        if (total <= 0) {
            return "50.0";
        }
        long offset = Duration.between(startAt, fetchedAt).toMillis();
        return percent(offset * 100.0 / total);
    }

    /** 纵轴：价格越高越靠上，量程为 0（全部同价）时居中，避免除零。 */
    private String yPercent(BigDecimal price, BigDecimal minPrice, BigDecimal maxPrice) {
        if (minPrice == null || maxPrice == null || maxPrice.compareTo(minPrice) == 0) {
            return FLAT_Y;
        }
        double ratio = maxPrice.subtract(price).doubleValue()
                / maxPrice.subtract(minPrice).doubleValue();
        return percent(ratio * 100.0);
    }

    /** 百分比统一保留 1 位小数并夹在 0–100，避免模板里再格式化。 */
    private String percent(double value) {
        double clamped = Math.max(0.0, Math.min(100.0, value));
        return BigDecimal.valueOf(clamped)
                .setScale(1, RoundingMode.HALF_UP)
                .toPlainString();
    }
}
