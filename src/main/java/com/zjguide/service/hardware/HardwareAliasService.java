package com.zjguide.service.hardware;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.HardwareAlias;
import com.zjguide.domain.mapper.HardwareAliasMapper;
import com.zjguide.domain.mapper.HardwareMapper;
import com.zjguide.service.hardware.dto.AliasView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 别名维护（H03，FR-HW-06 / FR-AD-04）：按型号增删，保存前做归一化冲突检测。
 *
 * <p>{@code alias_norm} 全局唯一，归一化规则见 {@link HardwareSearchNormalizer}，
 * 与搜索和种子数据保持同一口径。这里不做自动合并——冲突时指出占用方，由管理员决定怎么处理。</p>
 */
@Service
public class HardwareAliasService {

    /** FR-HW-06：每型号 1–3 个别名。 */
    private static final int MAX_ALIASES_PER_HARDWARE = 3;
    /** 与 hardware_alias.alias VARCHAR(120) 对齐。 */
    private static final int MAX_ALIAS_LENGTH = 120;

    private final HardwareAliasMapper aliasMapper;
    private final HardwareMapper hardwareMapper;

    public HardwareAliasService(HardwareAliasMapper aliasMapper, HardwareMapper hardwareMapper) {
        this.aliasMapper = aliasMapper;
        this.hardwareMapper = hardwareMapper;
    }

    /** 某型号的全部别名，按 ID 升序（即录入顺序）。 */
    @Transactional(readOnly = true)
    public List<AliasView> list(Long hardwareId) {
        requireHardware(hardwareId);
        return aliasMapper.selectList(new LambdaQueryWrapper<HardwareAlias>()
                        .eq(HardwareAlias::getHardwareId, hardwareId)
                        .orderByAsc(HardwareAlias::getId))
                .stream()
                .map(this::toView)
                .toList();
    }

    /**
     * 新增别名。
     *
     * @throws BusinessException 型号不存在 404；空白、超长、归一化为空、超数量、归一化冲突 400
     */
    @Transactional
    public AliasView add(Long hardwareId, String alias) {
        requireHardware(hardwareId);
        if (alias == null || alias.isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "别名不能为空");
        }
        String value = alias.trim();
        if (value.length() > MAX_ALIAS_LENGTH) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "别名不能超过 " + MAX_ALIAS_LENGTH + " 个字符");
        }
        String aliasNorm = HardwareSearchNormalizer.normalize(value);
        if (aliasNorm.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "别名去掉空格与连字符后不能为空");
        }
        rejectDuplicate(hardwareId, aliasNorm);
        long existing = aliasMapper.selectCount(new LambdaQueryWrapper<HardwareAlias>()
                .eq(HardwareAlias::getHardwareId, hardwareId));
        if (existing >= MAX_ALIASES_PER_HARDWARE) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "每个型号最多 " + MAX_ALIASES_PER_HARDWARE + " 个别名，请先删除不用的别名");
        }

        HardwareAlias entity = new HardwareAlias();
        entity.setHardwareId(hardwareId);
        entity.setAlias(value);
        entity.setAliasNorm(aliasNorm);
        aliasMapper.insert(entity);
        return toView(entity);
    }

    /** 删除别名；别名不属于该型号时按不存在处理，避免跨型号误删。 */
    @Transactional
    public void delete(Long hardwareId, Long aliasId) {
        requireHardware(hardwareId);
        HardwareAlias alias = aliasId == null ? null : aliasMapper.selectById(aliasId);
        if (alias == null || !hardwareId.equals(alias.getHardwareId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "别名不存在");
        }
        aliasMapper.deleteById(aliasId);
    }

    private void rejectDuplicate(Long hardwareId, String aliasNorm) {
        HardwareAlias existing = aliasMapper.selectOne(new LambdaQueryWrapper<HardwareAlias>()
                .eq(HardwareAlias::getAliasNorm, aliasNorm));
        if (existing == null) {
            return;
        }
        if (hardwareId.equals(existing.getHardwareId())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "该型号已有相同别名：" + existing.getAlias());
        }
        throw new BusinessException(ErrorCode.BAD_REQUEST,
                "别名已被占用：" + existing.getAlias() + "（型号 #" + existing.getHardwareId() + "）");
    }

    private void requireHardware(Long hardwareId) {
        if (hardwareId == null || hardwareMapper.selectById(hardwareId) == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "硬件不存在");
        }
    }

    private AliasView toView(HardwareAlias alias) {
        return new AliasView(alias.getId(), alias.getHardwareId(), alias.getAlias(), alias.getAliasNorm());
    }
}
