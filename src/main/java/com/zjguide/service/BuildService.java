package com.zjguide.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.Build;
import com.zjguide.domain.entity.BuildItem;
import com.zjguide.domain.entity.Favorite;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.mapper.BuildItemMapper;
import com.zjguide.domain.mapper.BuildMapper;
import com.zjguide.domain.mapper.FavoriteMapper;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.engine.CompatEngine;
import com.zjguide.engine.CompatLevel;
import com.zjguide.engine.CompatResult;
import com.zjguide.engine.PricingService;
import com.zjguide.engine.Slot;
import com.zjguide.service.dto.BuildDetail;
import com.zjguide.service.dto.BuildItemInput;
import com.zjguide.service.dto.BuildPlazaPage;
import com.zjguide.service.dto.BuildSaveCommand;
import com.zjguide.service.dto.BuildSummary;
import com.zjguide.service.price.dto.QuoteItem;
import com.zjguide.service.price.dto.QuoteLine;
import com.zjguide.service.price.dto.QuoteResult;
import com.zjguide.web.form.BuildPlazaQueryForm;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 方案统一操作能力（B03）。
 *
 * <p>全项目只有本类写 {@code build} / {@code build_item}。计价调用 P02
 * {@link PricingService}，兼容判定调用 {@link CompatEngine}，当前用户调用
 * {@link CurrentUserService}，三者都不在本类重复实现。</p>
 */
@Service
@Transactional
public class BuildService {

    private static final Set<String> ALLOWED_SOURCES = Set.of("MANUAL", "AI");
    private static final Set<String> ALLOWED_STATUS = Set.of("0", "1");
    private static final int STATUS_ENABLED = 1;
    /** build.status=1：公开方案，游客可凭分享码浏览。 */
    private static final int STATUS_PUBLIC = 1;

    private final BuildMapper buildMapper;
    private final BuildItemMapper buildItemMapper;
    private final FavoriteMapper favoriteMapper;
    private final HardwareMapper hardwareMapper;
    private final CurrentUserService currentUserService;
    private final PricingService pricingService;
    private final CompatEngine compatEngine;

    public BuildService(BuildMapper buildMapper,
                        BuildItemMapper buildItemMapper,
                        FavoriteMapper favoriteMapper,
                        HardwareMapper hardwareMapper,
                        CurrentUserService currentUserService,
                        PricingService pricingService,
                        CompatEngine compatEngine) {
        this.buildMapper = buildMapper;
        this.buildItemMapper = buildItemMapper;
        this.favoriteMapper = favoriteMapper;
        this.hardwareMapper = hardwareMapper;
        this.currentUserService = currentUserService;
        this.pricingService = pricingService;
        this.compatEngine = compatEngine;
    }

    /** 保存新方案；分享码只在创建时生成。 */
    public BuildDetail create(BuildSaveCommand command) {
        Long userId = currentUserService.requireLogin().id();
        Prepared prepared = prepare(command);

        Build build = new Build();
        build.setUserId(userId);
        build.setTitle(prepared.title());
        build.setSource(prepared.source());
        build.setStatus(prepared.status());
        build.setTotalPrice(prepared.totalPrice());
        build.setShareCode(Build.newShareCode());
        buildMapper.insert(build);
        insertItems(build.getId(), prepared.items());

        Build saved = buildMapper.selectById(build.getId());
        return toDetail(saved, prepared.items(), prepared.compatResults());
    }

    /** 编辑本人方案；替换全部明细，保留 share_code。 */
    public BuildDetail update(Long id, BuildSaveCommand command) {
        Long userId = currentUserService.requireLogin().id();
        Build existing = requireOwned(id, userId);
        Prepared prepared = prepare(command);

        existing.setTitle(prepared.title());
        existing.setSource(prepared.source());
        existing.setStatus(prepared.status());
        existing.setTotalPrice(prepared.totalPrice());
        buildMapper.updateById(existing);

        buildItemMapper.delete(new LambdaQueryWrapper<BuildItem>()
                .eq(BuildItem::getBuildId, id));
        insertItems(id, prepared.items());

        Build saved = buildMapper.selectById(id);
        return toDetail(saved, prepared.items(), prepared.compatResults());
    }

    /** 删除本人方案；同一事务清理明细与收藏引用。 */
    public void delete(Long id) {
        Long userId = currentUserService.requireLogin().id();
        requireOwned(id, userId);

        buildItemMapper.delete(new LambdaQueryWrapper<BuildItem>()
                .eq(BuildItem::getBuildId, id));
        favoriteMapper.delete(new LambdaQueryWrapper<Favorite>()
                .eq(Favorite::getBuildId, id));
        buildMapper.deleteById(id);
    }

    /** 当前用户的方案列表；预置方案不进入。 */
    @Transactional(readOnly = true)
    public List<BuildSummary> listMine() {
        Long userId = currentUserService.requireLogin().id();
        List<Build> builds = buildMapper.selectList(new LambdaQueryWrapper<Build>()
                .eq(Build::getUserId, userId)
                .orderByDesc(Build::getUpdatedAt));
        return builds.stream().map(this::toSummary).toList();
    }

    /** 方案广场（B07）：公开用户方案，排除 PRESET，按来源和价格区间筛选。 */
    @Transactional(readOnly = true)
    public BuildPlazaPage listPublic(BuildPlazaQueryForm form) {        BuildPlazaQueryForm query = form == null
                ? new BuildPlazaQueryForm(null, null, null, null, null) : form;
        String source = query.source() == null || query.source().isBlank() ? null : query.source().trim();
        if (source != null && !Set.of("MANUAL", "AI").contains(source)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "来源不合法");
        }
        BigDecimal min = query.minPrice();
        BigDecimal max = query.maxPrice();
        if ((min != null && min.signum() < 0) || (max != null && max.signum() < 0)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "价格区间不能为负");
        }
        if (min != null && max != null && min.compareTo(max) > 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "最低价不能高于最高价");
        }

        int page = query.page() == null || query.page() < 1 ? 1 : query.page();
        int size = query.size() == null || query.size() < 1 ? 12 : Math.min(query.size(), 50);
        LambdaQueryWrapper<Build> wrapper = new LambdaQueryWrapper<Build>()
                .eq(Build::getStatus, STATUS_PUBLIC)
                .ne(Build::getSource, "PRESET")
                .orderByDesc(Build::getUpdatedAt)
                .orderByDesc(Build::getId);
        if (source != null) {
            wrapper.eq(Build::getSource, source);
        }
        if (min != null) {
            wrapper.ge(Build::getTotalPrice, min);
        }
        if (max != null) {
            wrapper.le(Build::getTotalPrice, max);
        }

        List<Build> builds = buildMapper.selectList(wrapper);
        int total = builds.size();
        int totalPages = (total + size - 1) / size;
        int from = Math.min((page - 1) * size, total);
        int to = Math.min(from + size, total);
        List<BuildSummary> items = builds.subList(from, to).stream().map(this::toSummary).toList();
        return new BuildPlazaPage(items, total, page, size, totalPages);
    }

    /** 平台预置方案列表（B05）：20 套 PRESET，按参考总价升序，游客可见。 */
    @Transactional(readOnly = true)
    public List<BuildSummary> listPresets() {
        return buildMapper.selectList(new LambdaQueryWrapper<Build>()
                        .eq(Build::getSource, "PRESET")
                        .eq(Build::getStatus, STATUS_PUBLIC)
                        .isNull(Build::getUserId)
                        .orderByAsc(Build::getTotalPrice)
                        .orderByAsc(Build::getId))
                .stream()
                .map(this::toSummary)
                .toList();
    }

    /** 平台预置方案详情（B05）：只允许 PRESET、启用、无归属的方案，其余按 404 处理。 */
    @Transactional(readOnly = true)
    public BuildDetail getPreset(Long id) {
        if (id == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "预置方案不存在");
        }
        Build build = buildMapper.selectById(id);
        if (build == null || !"PRESET".equals(build.getSource())
                || build.getUserId() != null
                || build.getStatus() == null || build.getStatus() != STATUS_PUBLIC) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "预置方案不存在");
        }
        return toDetail(build);
    }

    /** 当前用户的方案详情；他人方案按无权限处理。 */
    @Transactional(readOnly = true)
    public BuildDetail getMine(Long id) {
        Long userId = currentUserService.requireLogin().id();
        return toDetail(requireOwned(id, userId));
    }

    /**
     * 游客按分享码只读浏览公开方案（B04）。
     *
     * <p>仅 {@code status=1} 公开方案可见；草稿、下架、不存在或空码统一按 404，
     * 避免通过错误差异枚举方案存在性。只读，不触碰任何写入路径。</p>
     */
    @Transactional(readOnly = true)
    public BuildDetail getSharedByCode(String shareCode) {
        if (shareCode == null || shareCode.isBlank()) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "方案不存在或未公开");
        }
        Build build = buildMapper.selectOne(new LambdaQueryWrapper<Build>()
                .eq(Build::getShareCode, shareCode.trim()));
        if (build == null || build.getStatus() == null || build.getStatus() != STATUS_PUBLIC) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "方案不存在或未公开");
        }
        return toDetail(build);
    }

    private Build requireOwned(Long id, Long userId) {
        if (id == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "方案不存在");
        }
        Build build = buildMapper.selectById(id);
        if (build == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "方案不存在");
        }
        if (!userId.equals(build.getUserId()) || "PRESET".equals(build.getSource())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "无权操作该方案");
        }
        return build;
    }

    private Prepared prepare(BuildSaveCommand command) {
        if (command == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请求体不能为空");
        }

        String title = command.title() == null ? "" : command.title().trim();
        if (title.isEmpty() || title.length() > 120) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "标题必须为 1～120 字符");
        }

        String source = command.source() == null || command.source().isBlank()
                ? "MANUAL" : command.source().trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_SOURCES.contains(source)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "source 仅支持 MANUAL / AI");
        }

        int status = command.status() == null ? 0 : command.status();
        if (!ALLOWED_STATUS.contains(String.valueOf(status))) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "status 仅支持 0 草稿 / 1 公开");
        }

        List<BuildItemInput> inputs = command.items();
        if (inputs == null || inputs.isEmpty() || inputs.size() > 9) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "明细必须为 1～9 条");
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
            String category = item.category().trim();
            Slot slot;
            try {
                slot = Slot.valueOf(category);
            } catch (IllegalArgumentException ex) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "槽位不合法：" + category);
            }
            if (!categories.add(category)) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "同一槽位只能选一件：" + category);
            }
            if (!hardwareIds.add(item.hardwareId())) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "同一硬件不能重复选择：" + item.hardwareId());
            }
            quantities.put(slot, item.qty());
        }

        Map<Long, Hardware> hardwareById = hardwareMapper.selectBatchIds(hardwareIds).stream()
                .collect(Collectors.toMap(Hardware::getId, Function.identity()));

        EnumMap<Slot, Hardware> selected = new EnumMap<>(Slot.class);
        List<ResolvedItem> resolved = new ArrayList<>(inputs.size());
        List<QuoteLine> quoteLines = new ArrayList<>(inputs.size());
        for (BuildItemInput item : inputs) {
            Hardware hardware = hardwareById.get(item.hardwareId());
            if (hardware == null) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "硬件不存在：" + item.hardwareId());
            }
            if (hardware.getStatus() == null || hardware.getStatus() != STATUS_ENABLED) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "硬件已下架：" + item.hardwareId());
            }
            if (!item.category().equals(hardware.getCategory())) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        "槽位与硬件类目不一致：" + item.category());
            }
            selected.put(Slot.valueOf(item.category()), hardware);
            quoteLines.add(new QuoteLine(item.hardwareId(), item.qty()));
            resolved.add(new ResolvedItem(item, hardware, null));
        }

        QuoteResult quote = pricingService.quote(quoteLines);
        if (!quote.complete()) {
            String unavailable = quote.items().stream()
                    .filter(item -> item.status() == com.zjguide.service.price.PriceStatus.UNAVAILABLE)
                    .map(item -> item.brand() + " " + item.model())
                    .collect(Collectors.joining("、"));
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "存在缺价硬件" + (unavailable.isEmpty() ? "" : "（" + unavailable + "）")
                            + "，未计入总价，不能保存；请替换为有报价的型号");
        }
        Map<Long, QuoteItem> quoteById = quote.items().stream()
                .collect(Collectors.toMap(QuoteItem::hardwareId, Function.identity()));

        List<ResolvedItem> withPrices = new ArrayList<>(resolved.size());
        for (ResolvedItem item : resolved) {
            QuoteItem priced = quoteById.get(item.input().hardwareId());
            if (priced == null || priced.unitPrice() == null) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        "硬件缺价：" + item.input().hardwareId());
            }
            withPrices.add(new ResolvedItem(item.input(), item.hardware(), priced));
        }

        List<CompatResult> compatResults = compatEngine.check(selected, quantities);
        List<String> blocks = compatResults.stream()
                .filter(result -> result.level() == CompatLevel.BLOCK)
                .map(CompatResult::message)
                .toList();
        if (!blocks.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "存在不兼容配置：" + String.join("；", blocks));
        }

        return new Prepared(title, source, status, List.copyOf(withPrices),
                quote.totalPrice(), List.copyOf(compatResults));
    }

    private void insertItems(Long buildId, List<ResolvedItem> items) {
        for (ResolvedItem item : items) {
            BuildItem row = new BuildItem();
            row.setBuildId(buildId);
            row.setHardwareId(item.input().hardwareId());
            row.setCategory(item.input().category());
            row.setQty(item.input().qty());
            row.setUnitPrice(item.quote().unitPrice());
            row.setPlatform(item.quote().platform());
            buildItemMapper.insert(row);
        }
    }

    private BuildSummary toSummary(Build build) {
        return new BuildSummary(build.getId(), build.getTitle(), build.getSource(),
                build.getStatus(), build.getTotalPrice(), build.getShareCode(),
                build.getCreatedAt(), build.getUpdatedAt());
    }

    private BuildDetail toDetail(Build build, List<ResolvedItem> items,
                                 List<CompatResult> compatResults) {
        List<BuildDetail.Item> views = items.stream()
                .map(item -> new BuildDetail.Item(
                        item.input().hardwareId(),
                        item.input().category(),
                        item.input().qty(),
                        item.quote().unitPrice(),
                        item.quote().platform(),
                        item.hardware().getBrand(),
                        item.hardware().getModel()))
                .toList();
        return new BuildDetail(build.getId(), build.getTitle(), build.getSource(),
                build.getStatus(), build.getShareCode(), build.getTotalPrice(),
                build.getCreatedAt(), build.getUpdatedAt(), views, compatResults);
    }

    private BuildDetail toDetail(Build build) {
        List<BuildItem> rows = buildItemMapper.selectList(new LambdaQueryWrapper<BuildItem>()
                .eq(BuildItem::getBuildId, build.getId())
                .orderByAsc(BuildItem::getCategory));
        Map<Long, Hardware> hardwareById = rows.isEmpty()
                ? Map.of()
                : hardwareMapper.selectBatchIds(rows.stream()
                        .map(BuildItem::getHardwareId).toList()).stream()
                        .collect(Collectors.toMap(Hardware::getId, Function.identity()));

        EnumMap<Slot, Hardware> selected = new EnumMap<>(Slot.class);
        EnumMap<Slot, Integer> quantities = new EnumMap<>(Slot.class);
        for (BuildItem row : rows) {
            Hardware hardware = hardwareById.get(row.getHardwareId());
            if (hardware != null) {
                selected.put(Slot.valueOf(row.getCategory()), hardware);
                quantities.put(Slot.valueOf(row.getCategory()), row.getQty());
            }
        }
        List<CompatResult> compatResults = compatEngine.check(selected, quantities);

        List<BuildDetail.Item> views = rows.stream()
                .map(row -> {
                    Hardware hardware = hardwareById.get(row.getHardwareId());
                    return new BuildDetail.Item(row.getHardwareId(), row.getCategory(),
                            row.getQty(), row.getUnitPrice(), row.getPlatform(),
                            hardware == null ? null : hardware.getBrand(),
                            hardware == null ? null : hardware.getModel());
                })
                .toList();

        return new BuildDetail(build.getId(), build.getTitle(), build.getSource(),
                build.getStatus(), build.getShareCode(), build.getTotalPrice(),
                build.getCreatedAt(), build.getUpdatedAt(), views, compatResults);
    }

    private record ResolvedItem(BuildItemInput input, Hardware hardware, QuoteItem quote) {
    }

    private record Prepared(String title, String source, int status,
                            List<ResolvedItem> items, BigDecimal totalPrice,
                            List<CompatResult> compatResults) {
    }
}
