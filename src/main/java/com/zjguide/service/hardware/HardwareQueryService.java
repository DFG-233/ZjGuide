package com.zjguide.service.hardware;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.entity.HardwareAlias;
import com.zjguide.domain.mapper.HardwareAliasMapper;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.engine.PricingService;
import com.zjguide.service.hardware.dto.CategorySummary;
import com.zjguide.service.hardware.dto.HardwareListItem;
import com.zjguide.service.hardware.dto.HardwarePageResult;
import com.zjguide.service.price.PriceStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 硬件列表查询（H02）：类目计数、筛选、排序、分页。
 *
 * <p>价格一律走 {@link PricingService#priceOfBatch}，与详情页、攒机总价共用一套口径。
 * 不逐件查价、不自己读报价表。</p>
 *
 * <p>为什么筛选排序在内存里做：{@code hardware} 表不存现价，有效价由报价快照与参考价降级算出，
 * 无法用一条 SQL 完成。在售型号目标规模约 102 条，批量取价后内存排序的成本可忽略。</p>
 */
@Service
public class HardwareQueryService {

    /** 默认每页条数。卡片布局下 12 条正好铺满常见桌面屏。 */
    public static final int DEFAULT_PAGE_SIZE = 12;
    /** 每页条数上限，防止一次拉全表。 */
    public static final int MAX_PAGE_SIZE = 50;

    private static final int STATUS_ON_SALE = 1;
    /** 价格并列时的平台优先级，与 P01 的最低价取值顺序保持一致。 */
    private static final List<String> PLATFORM_ORDER = List.of("JD", "TAOBAO", "PDD");

    private final HardwareMapper hardwareMapper;
    private final HardwareAliasMapper aliasMapper;
    private final PricingService pricingService;

    public HardwareQueryService(HardwareMapper hardwareMapper,
                                HardwareAliasMapper aliasMapper,
                                PricingService pricingService) {
        this.hardwareMapper = hardwareMapper;
        this.aliasMapper = aliasMapper;
        this.pricingService = pricingService;
    }

    /**
     * 首页九类在售数量。九个类目固定全量返回，没有在售型号时计数为 0。
     */
    @Transactional(readOnly = true)
    public List<CategorySummary> categorySummaries() {
        List<Hardware> rows = hardwareMapper.selectList(new LambdaQueryWrapper<Hardware>()
                .select(Hardware::getCategory)
                .eq(Hardware::getStatus, STATUS_ON_SALE));
        Map<String, Long> countByCategory = rows.stream()
                .map(Hardware::getCategory)
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(category -> category, Collectors.counting()));

        List<CategorySummary> summaries = new ArrayList<>(HardwareCategory.values().length);
        for (HardwareCategory category : HardwareCategory.values()) {
            summaries.add(new CategorySummary(category.code(), category.label(),
                    countByCategory.getOrDefault(category.code(), 0L).intValue()));
        }
        return List.copyOf(summaries);
    }

    /**
     * 分页查询在售硬件。
     *
     * @param category 九类之一；为空表示全部类目
     * @param brands   品牌多选；为空表示不限
     * @param minPrice 有效价下限，含边界；为空表示不限
     * @param maxPrice 有效价上限，含边界；为空表示不限
     * @param keyword  关键字，归一化后命中型号 / 品牌 / 别名；为空表示不限
     * @param sort     price_asc / price_desc / perf_asc / perf_desc；为空按 ID 升序
     * @param page     页码，从 1 开始；为空或非正按 1
     * @param size     每页条数；为空或非正按 12，超过 50 按 50
     * @throws BusinessException 类目未知、排序值未知、价格区间非法时抛 {@code BAD_REQUEST}
     */
    @Transactional(readOnly = true)
    public HardwarePageResult list(String category, List<String> brands,
                                   BigDecimal minPrice, BigDecimal maxPrice, String keyword,
                                   String sort, Integer page, Integer size) {
        String categoryCode = normalizeCategory(category);
        List<String> brandNames = normalizeBrands(brands);
        validatePriceRange(minPrice, maxPrice);
        SortKey sortKey = SortKey.of(sort);

        int pageNo = page == null || page < 1 ? 1 : page;
        int pageSize = size == null || size < 1 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);

        List<Hardware> candidates = filterByKeyword(selectCandidates(categoryCode, brandNames), keyword);
        List<HardwareListItem> items = buildItems(candidates).stream()
                .filter(item -> withinPriceRange(item.price(), minPrice, maxPrice))
                .sorted(comparatorOf(sortKey))
                .toList();

        int total = items.size();
        int totalPages = (total + pageSize - 1) / pageSize;
        long from = (long) (pageNo - 1) * pageSize;
        List<HardwareListItem> pageItems = from >= total
                ? List.of()
                : List.copyOf(items.subList((int) from, (int) Math.min(from + pageSize, total)));

        return new HardwarePageResult(pageItems, total, pageNo, pageSize, totalPages,
                brandOptions(categoryCode));
    }

    private List<Hardware> selectCandidates(String categoryCode, List<String> brandNames) {
        LambdaQueryWrapper<Hardware> query = new LambdaQueryWrapper<Hardware>()
                .eq(Hardware::getStatus, STATUS_ON_SALE)
                .orderByAsc(Hardware::getId);
        if (categoryCode != null) {
            query.eq(Hardware::getCategory, categoryCode);
        }
        if (!brandNames.isEmpty()) {
            query.in(Hardware::getBrand, brandNames);
        }
        return hardwareMapper.selectList(query);
    }

    /**
     * 关键字过滤（H03，FR-HW-02）：归一化后对型号、品牌做包含匹配，别名命中即保留所属型号。
     *
     * <p>别名按候选 ID 一次取回再内存过滤：在售规模约 102 型号 / 300 别名，
     * 且归一化后的值不是数据库列，无法直接走索引。</p>
     */
    private List<Hardware> filterByKeyword(List<Hardware> candidates, String keyword) {
        String keywordNorm = HardwareSearchNormalizer.normalize(keyword);
        if (keywordNorm.isEmpty() || candidates.isEmpty()) {
            return candidates;
        }
        List<Long> candidateIds = candidates.stream().map(Hardware::getId).toList();
        Set<Long> aliasMatchedIds = aliasMapper.selectList(new LambdaQueryWrapper<HardwareAlias>()
                        .in(HardwareAlias::getHardwareId, candidateIds))
                .stream()
                .filter(alias -> alias.getAliasNorm() != null
                        && alias.getAliasNorm().contains(keywordNorm))
                .map(HardwareAlias::getHardwareId)
                .collect(Collectors.toSet());

        return candidates.stream()
                .filter(hardware -> aliasMatchedIds.contains(hardware.getId())
                        || HardwareSearchNormalizer.normalize(hardware.getModel()).contains(keywordNorm)
                        || HardwareSearchNormalizer.normalize(hardware.getBrand()).contains(keywordNorm))
                .toList();
    }

    /**
     * 品牌选项只按「在售 + 当前类目」计算，忽略已选品牌与价格区间；
     * 否则勾掉一个品牌后它就消失，用户无法再勾回来。
     */
    private List<String> brandOptions(String categoryCode) {
        LambdaQueryWrapper<Hardware> query = new LambdaQueryWrapper<Hardware>()
                .select(Hardware::getBrand)
                .eq(Hardware::getStatus, STATUS_ON_SALE);
        if (categoryCode != null) {
            query.eq(Hardware::getCategory, categoryCode);
        }
        return hardwareMapper.selectList(query).stream()
                .map(Hardware::getBrand)
                .filter(Objects::nonNull)
                .filter(brand -> !brand.isBlank())
                .distinct()
                .sorted()
                .toList();
    }

    private List<HardwareListItem> buildItems(List<Hardware> candidates) {
        if (candidates.isEmpty()) {
            return List.of();
        }
        Map<Long, PricingService.PricedItem> priceById = new LinkedHashMap<>();
        for (PricingService.PricedItem priced : pricingService.priceOfBatch(
                candidates.stream().map(Hardware::getId).toList())) {
            priceById.put(priced.hardwareId(), priced);
        }

        List<HardwareListItem> items = new ArrayList<>(candidates.size());
        for (Hardware hardware : candidates) {
            PricingService.PricedItem priced = priceById.get(hardware.getId());
            BigDecimal price = priced == null ? null : priced.unitPrice();
            PriceStatus status = priced == null || priced.status() == null
                    ? PriceStatus.UNAVAILABLE
                    : priced.status();
            items.add(new HardwareListItem(
                    hardware.getId(),
                    hardware.getCategory(),
                    hardware.getBrand(),
                    hardware.getModel(),
                    hardware.getPerfScore(),
                    price,
                    priced == null ? null : priced.platform(),
                    status,
                    noteOf(status)));
        }
        return items;
    }

    private String noteOf(PriceStatus status) {
        return switch (status) {
            case REFERENCE_PRICE -> "参考价，价格可能已变动";
            case UNAVAILABLE -> "暂无报价";
            default -> null;
        };
    }

    /**
     * 价格区间判定：设置了任一边界时，无价件无法证明自己落在区间内，一律排除。
     */
    private boolean withinPriceRange(BigDecimal price, BigDecimal minPrice, BigDecimal maxPrice) {
        if (minPrice == null && maxPrice == null) {
            return true;
        }
        if (price == null) {
            return false;
        }
        if (minPrice != null && price.compareTo(minPrice) < 0) {
            return false;
        }
        return maxPrice == null || price.compareTo(maxPrice) <= 0;
    }

    /**
     * 排序规则。
     *
     * <p>价格排序时无价件无论升降序都沉底；同价按平台 JD &gt; TAOBAO &gt; PDD，
     * 再按 ID 升序，保证分页稳定。性能排序同理，空值沉底。</p>
     */
    private Comparator<HardwareListItem> comparatorOf(SortKey sortKey) {
        if (sortKey == null) {
            return Comparator.comparing(HardwareListItem::id);
        }
        return switch (sortKey) {
            case PRICE_ASC -> Comparator
                    .<HardwareListItem, Boolean>comparing(item -> item.price() == null)
                    .thenComparing(HardwareListItem::price, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparingInt(item -> platformRank(item.platform()))
                    .thenComparing(HardwareListItem::id);
            case PRICE_DESC -> Comparator
                    .<HardwareListItem, Boolean>comparing(item -> item.price() == null)
                    .thenComparing(HardwareListItem::price, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparingInt(item -> platformRank(item.platform()))
                    .thenComparing(HardwareListItem::id);
            case PERF_ASC -> Comparator
                    .<HardwareListItem, Boolean>comparing(item -> item.perfScore() == null)
                    .thenComparing(HardwareListItem::perfScore, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(HardwareListItem::id);
            case PERF_DESC -> Comparator
                    .<HardwareListItem, Boolean>comparing(item -> item.perfScore() == null)
                    .thenComparing(HardwareListItem::perfScore, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(HardwareListItem::id);
        };
    }

    private int platformRank(String platform) {
        int index = platform == null ? -1 : PLATFORM_ORDER.indexOf(platform);
        return index < 0 ? PLATFORM_ORDER.size() : index;
    }

    private String normalizeCategory(String category) {
        if (category == null || category.isBlank()) {
            return null;
        }
        return HardwareCategory.of(category)
                .orElseThrow(() -> new BusinessException(ErrorCode.BAD_REQUEST, "未知的硬件类目：" + category))
                .code();
    }

    private List<String> normalizeBrands(List<String> brands) {
        if (brands == null || brands.isEmpty()) {
            return List.of();
        }
        return brands.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(brand -> !brand.isEmpty())
                .distinct()
                .toList();
    }

    private void validatePriceRange(BigDecimal minPrice, BigDecimal maxPrice) {
        if (minPrice != null && minPrice.signum() < 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "价格下限不能为负数");
        }
        if (maxPrice != null && maxPrice.signum() < 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "价格上限不能为负数");
        }
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "价格下限不能大于上限");
        }
    }

    /** 排序取值。未知取值必须报错，避免拼错参数时静默按默认顺序返回。 */
    private enum SortKey {

        PRICE_ASC("price_asc"),
        PRICE_DESC("price_desc"),
        PERF_ASC("perf_asc"),
        PERF_DESC("perf_desc");

        private final String value;

        SortKey(String value) {
            this.value = value;
        }

        static SortKey of(String raw) {
            if (raw == null || raw.isBlank()) {
                return null;
            }
            String normalized = raw.trim().toLowerCase();
            for (SortKey key : values()) {
                if (key.value.equals(normalized)) {
                    return key;
                }
            }
            throw new BusinessException(ErrorCode.BAD_REQUEST, "未知的排序方式：" + raw);
        }
    }
}
