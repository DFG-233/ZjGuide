package com.zjguide.service.hardware;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.BuildItem;
import com.zjguide.domain.entity.Hardware;
import com.zjguide.domain.entity.HardwareAlias;
import com.zjguide.domain.entity.Price;
import com.zjguide.domain.mapper.BuildItemMapper;
import com.zjguide.domain.mapper.HardwareAliasMapper;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.domain.mapper.PriceMapper;
import com.zjguide.service.hardware.dto.HardwareAdminView;
import com.zjguide.service.hardware.dto.HardwareUpsertRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 后台硬件管理（H05，FR-AD-03）：增删改查与保存前校验。
 *
 * <p>校验口径来源：字段字典 §2 固定列与 §3 兼容字段。params 是展示字段，字典里是「建议键」，
 * 缺失由详情页显示「未知」，因此只校验 JSON 语法；compat_tags 的必填键缺失会让兼容规则静默变成
 * 「无法判断」，必须在保存前拦截。</p>
 *
 * <p>权限不在这里处理：接口路径以 {@code /admin/api/} 开头，由 {@code AdminInterceptor} 统一校验。</p>
 */
@Service
public class HardwareAdminService {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final int STATUS_ON_SALE = 1;
    private static final int STATUS_OFF_SALE = 0;
    private static final int MAX_PERF_SCORE = 100;
    private static final int MAX_BRAND_LENGTH = 50;
    private static final int MAX_MODEL_LENGTH = 120;

    private final HardwareMapper hardwareMapper;
    private final PriceMapper priceMapper;
    private final BuildItemMapper buildItemMapper;
    private final HardwareAliasMapper aliasMapper;

    public HardwareAdminService(HardwareMapper hardwareMapper,
                                PriceMapper priceMapper,
                                BuildItemMapper buildItemMapper,
                                HardwareAliasMapper aliasMapper) {
        this.hardwareMapper = hardwareMapper;
        this.priceMapper = priceMapper;
        this.buildItemMapper = buildItemMapper;
        this.aliasMapper = aliasMapper;
    }

    /**
     * 后台列表：含下架型号。
     *
     * <p>按 ID 倒序，新建的排前面；不分页——型号目标规模约 102 条，一次列全便于检索。</p>
     *
     * @param category 九类之一；为空表示全部
     * @param status   0 下架 / 1 在售；为空表示全部
     * @param keyword  匹配品牌或型号，包含即可；为空表示不限
     */
    @Transactional(readOnly = true)
    public List<HardwareAdminView> list(String category, Integer status, String keyword) {
        LambdaQueryWrapper<Hardware> query = new LambdaQueryWrapper<Hardware>()
                .orderByDesc(Hardware::getId);
        if (category != null && !category.isBlank()) {
            query.eq(Hardware::getCategory, normalizeCategory(category));
        }
        if (status != null) {
            query.eq(Hardware::getStatus, requireStatus(status));
        }
        if (keyword != null && !keyword.isBlank()) {
            String value = keyword.trim();
            query.and(wrapper -> wrapper
                    .like(Hardware::getBrand, value)
                    .or()
                    .like(Hardware::getModel, value));
        }
        return hardwareMapper.selectList(query).stream().map(this::toView).toList();
    }

    /** 按 ID 读取原始记录，供编辑表单回填。 */
    @Transactional(readOnly = true)
    public HardwareAdminView detail(Long id) {
        return toView(requireById(id));
    }

    /** 新增型号；保存后由前台列表 / 详情直接读到，无需清缓存。 */
    @Transactional
    public HardwareAdminView create(HardwareUpsertRequest request) {
        Hardware hardware = buildValidated(request, null);
        hardwareMapper.insert(hardware);
        return toView(requireById(hardware.getId()));
    }

    /**
     * 全量覆盖型号。走 {@code LambdaUpdateWrapper} 而非 {@code updateById}，
     * 因为后者默认跳过 null 字段，清空 params 或参考价会不生效。
     */
    @Transactional
    public HardwareAdminView update(Long id, HardwareUpsertRequest request) {
        requireById(id);
        Hardware hardware = buildValidated(request, id);
        hardwareMapper.update(null, new LambdaUpdateWrapper<Hardware>()
                .eq(Hardware::getId, id)
                .set(Hardware::getCategory, hardware.getCategory())
                .set(Hardware::getBrand, hardware.getBrand())
                .set(Hardware::getModel, hardware.getModel())
                .set(Hardware::getParams, hardware.getParams())
                .set(Hardware::getCompatTags, hardware.getCompatTags())
                .set(Hardware::getPerfScore, hardware.getPerfScore())
                .set(Hardware::getRefPrice, hardware.getRefPrice())
                .set(Hardware::getStatus, hardware.getStatus())
                .set(Hardware::getUpdatedAt, LocalDateTime.now()));
        return toView(requireById(id));
    }

    /** 上下架：0 下架后前台列表不再显示，详情页仍可访问。 */
    @Transactional
    public HardwareAdminView updateStatus(Long id, Integer status) {
        requireById(id);
        int normalized = requireStatus(status);
        hardwareMapper.update(null, new LambdaUpdateWrapper<Hardware>()
                .eq(Hardware::getId, id)
                .set(Hardware::getStatus, normalized)
                .set(Hardware::getUpdatedAt, LocalDateTime.now()));
        return toView(requireById(id));
    }

    /**
     * 删除型号。
     *
     * <p>报价、方案条目、别名都有外键引用，存在任一条即拒绝物理删除，提示改用下架；
     * 不做级联删除，避免方案历史价与报价快照被一起抹掉。</p>
     */
    @Transactional
    public void delete(Long id) {
        requireById(id);
        long priceCount = priceMapper.selectCount(
                new LambdaQueryWrapper<Price>().eq(Price::getHardwareId, id));
        long buildItemCount = buildItemMapper.selectCount(
                new LambdaQueryWrapper<BuildItem>().eq(BuildItem::getHardwareId, id));
        long aliasCount = aliasMapper.selectCount(
                new LambdaQueryWrapper<HardwareAlias>().eq(HardwareAlias::getHardwareId, id));
        if (priceCount + buildItemCount + aliasCount > 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "该型号已有报价 " + priceCount + " 条、方案引用 " + buildItemCount
                            + " 条、别名 " + aliasCount + " 条，不能删除；请改为下架");
        }
        hardwareMapper.deleteById(id);
    }

    /**
     * 校验并组装待写入实体；新增与编辑共用一套口径。
     *
     * @param selfId 编辑时为当前 ID，用于唯一性检查排除自身；新增传 null
     */
    private Hardware buildValidated(HardwareUpsertRequest request, Long selfId) {
        if (request == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请求内容不能为空");
        }
        String category = normalizeCategory(request.category());
        String brand = requireText(request.brand(), "品牌", MAX_BRAND_LENGTH);
        String model = requireText(request.model(), "型号", MAX_MODEL_LENGTH);
        Integer perfScore = requirePerfScore(request.perfScore());
        BigDecimal refPrice = normalizeRefPrice(request.refPrice());
        int status = request.status() == null ? STATUS_ON_SALE : requireStatus(request.status());
        String params = normalizeJsonObject(request.params(), "参数", false);
        String compatTags = normalizeJsonObject(request.compatTags(), "兼容标签", true);
        validateRequiredCompatKeys(category, compatTags);
        ensureBrandModelUnique(brand, model, selfId);

        Hardware hardware = new Hardware();
        hardware.setCategory(category);
        hardware.setBrand(brand);
        hardware.setModel(model);
        hardware.setParams(params);
        hardware.setCompatTags(compatTags);
        hardware.setPerfScore(perfScore);
        hardware.setRefPrice(refPrice);
        hardware.setStatus(status);
        return hardware;
    }

    private String normalizeCategory(String raw) {
        return HardwareCategory.of(raw)
                .orElseThrow(() -> new BusinessException(ErrorCode.BAD_REQUEST,
                        raw == null || raw.isBlank() ? "类目不能为空" : "未知的硬件类目：" + raw))
                .code();
    }

    private int requireStatus(Integer status) {
        if (status == null || (status != STATUS_ON_SALE && status != STATUS_OFF_SALE)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "状态只能是 0（下架）或 1（在售）");
        }
        return status;
    }

    private String requireText(String raw, String label, int maxLength) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, label + "不能为空");
        }
        String value = raw.trim();
        if (value.length() > maxLength) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    label + "不能超过 " + maxLength + " 个字符");
        }
        return value;
    }

    private Integer requirePerfScore(Integer perfScore) {
        if (perfScore == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "性能分不能为空");
        }
        if (perfScore < 0 || perfScore > MAX_PERF_SCORE) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "性能分必须在 0~100 之间");
        }
        return perfScore;
    }

    private BigDecimal normalizeRefPrice(BigDecimal refPrice) {
        if (refPrice == null) {
            return null;
        }
        if (refPrice.signum() <= 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "参考价必须大于 0，没有参考价请留空");
        }
        return refPrice.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * JSON 对象校验：空白时 params 存 null、compatTags 报错；非空白必须是合法的 JSON 对象。
     *
     * @return 去除首尾空白后的原文，未做重排，保留管理员输入格式
     */
    private String normalizeJsonObject(String raw, String label, boolean required) {
        if (raw == null || raw.isBlank()) {
            if (required) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, label + "不能为空，必须是 JSON 对象");
            }
            return null;
        }
        JsonNode root = parseJson(raw, label);
        if (root == null || !root.isObject()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    label + "必须是 JSON 对象，形如 {\"key\":\"value\"}");
        }
        return raw.trim();
    }

    /** 必填键按字段字典 §3，数组键必须是非空文本数组，其余必须是非空数值或字符串。 */
    private void validateRequiredCompatKeys(String category, String compatTags) {
        JsonNode tags = parseJson(compatTags, "兼容标签");
        for (String key : HardwareFieldDictionary.requiredCompatKeys(category)) {
            JsonNode value = tags.get(key);
            if (value == null || value.isNull()) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "兼容标签缺少必填键：" + key);
            }
            if (HardwareFieldDictionary.isArrayCompatKey(key)) {
                validateArrayKey(key, value);
            } else if (!value.isNumber() && !value.isTextual()) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        "兼容标签 " + key + " 必须是数值或字符串");
            } else if (value.isTextual() && value.asText().isBlank()) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "兼容标签 " + key + " 不能为空");
            }
        }
    }

    private void validateArrayKey(String key, JsonNode value) {
        if (!value.isArray() || value.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "兼容标签 " + key + " 必须是非空数组");
        }
        for (JsonNode element : value) {
            if (!element.isTextual() || element.asText().isBlank()) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        "兼容标签 " + key + " 的数组元素必须是非空字符串");
            }
        }
    }

    private JsonNode parseJson(String raw, String label) {
        try {
            return MAPPER.readTree(raw);
        } catch (JsonProcessingException ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    label + "不是合法 JSON，请检查括号、引号与逗号");
        }
    }

    private void ensureBrandModelUnique(String brand, String model, Long selfId) {
        LambdaQueryWrapper<Hardware> query = new LambdaQueryWrapper<Hardware>()
                .eq(Hardware::getBrand, brand)
                .eq(Hardware::getModel, model);
        if (selfId != null) {
            query.ne(Hardware::getId, selfId);
        }
        if (hardwareMapper.selectCount(query) > 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "该品牌下已存在型号：" + brand + " " + model);
        }
    }

    private Hardware requireById(Long id) {
        Hardware hardware = id == null ? null : hardwareMapper.selectById(id);
        if (hardware == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "硬件不存在");
        }
        return hardware;
    }

    private HardwareAdminView toView(Hardware hardware) {
        return new HardwareAdminView(
                hardware.getId(),
                hardware.getCategory(),
                HardwareCategory.of(hardware.getCategory())
                        .map(HardwareCategory::label)
                        .orElse(hardware.getCategory()),
                hardware.getBrand(),
                hardware.getModel(),
                hardware.getParams(),
                hardware.getCompatTags(),
                hardware.getPerfScore(),
                hardware.getRefPrice(),
                hardware.getStatus(),
                hardware.getUpdatedAt());
    }
}
