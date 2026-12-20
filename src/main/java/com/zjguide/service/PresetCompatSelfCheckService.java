package com.zjguide.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zjguide.common.BusinessException;
import com.zjguide.domain.entity.Build;
import com.zjguide.domain.entity.BuildItem;
import com.zjguide.domain.mapper.BuildItemMapper;
import com.zjguide.domain.mapper.BuildMapper;
import com.zjguide.engine.CompatLevel;
import com.zjguide.service.dto.BuildCheckResult;
import com.zjguide.service.dto.BuildItemInput;
import com.zjguide.service.dto.PresetSelfCheckResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * B05 平台预置方案兼容自检：丙线负责的方案能力与 0 阻断校验。
 *
 * <p>只读检查 {@code source=PRESET} 且 {@code user_id IS NULL} 的方案，
 * 明细逐套交给 {@link BuildCheckService} 做计价与兼容判定，不重写 P02 计价或 C 规则。
 * 预置数据导入与浏览展示属乙线，不在本类处理。</p>
 */
@Service
public class PresetCompatSelfCheckService {

    private static final String SOURCE_PRESET = "PRESET";

    private final BuildMapper buildMapper;
    private final BuildItemMapper buildItemMapper;
    private final BuildCheckService buildCheckService;

    public PresetCompatSelfCheckService(BuildMapper buildMapper,
                                        BuildItemMapper buildItemMapper,
                                        BuildCheckService buildCheckService) {
        this.buildMapper = buildMapper;
        this.buildItemMapper = buildItemMapper;
        this.buildCheckService = buildCheckService;
    }

    @Transactional(readOnly = true)
    public PresetSelfCheckResult checkAllPresetBuilds() {
        List<Build> presets = buildMapper.selectList(new LambdaQueryWrapper<Build>()
                .eq(Build::getSource, SOURCE_PRESET)
                .isNull(Build::getUserId)
                .orderByAsc(Build::getId));

        List<PresetSelfCheckResult.BlockedPreset> blocked = new ArrayList<>();
        for (Build preset : presets) {
            List<BuildItemInput> inputs = loadItems(preset.getId());
            if (inputs.isEmpty()) {
                blocked.add(new PresetSelfCheckResult.BlockedPreset(
                        preset.getId(), preset.getTitle(), List.of("预置方案明细为空")));
                continue;
            }
            try {
                BuildCheckResult checked = buildCheckService.check(inputs);
                if (checked.hasBlock()) {
                    blocked.add(new PresetSelfCheckResult.BlockedPreset(
                            preset.getId(), preset.getTitle(), blockMessages(checked)));
                }
            } catch (BusinessException ex) {
                String message = ex.getMessage() == null ? "预置方案数据不合法" : ex.getMessage();
                blocked.add(new PresetSelfCheckResult.BlockedPreset(
                        preset.getId(), preset.getTitle(), List.of(message)));
            }
        }
        return new PresetSelfCheckResult(presets.size(), blocked.size(), List.copyOf(blocked));
    }

    private List<BuildItemInput> loadItems(Long buildId) {
        return buildItemMapper.selectList(new LambdaQueryWrapper<BuildItem>()
                        .eq(BuildItem::getBuildId, buildId)
                        .orderByAsc(BuildItem::getCategory))
                .stream()
                .map(row -> new BuildItemInput(row.getHardwareId(), row.getCategory(), row.getQty()))
                .toList();
    }

    private List<String> blockMessages(BuildCheckResult result) {
        return result.compatResults().stream()
                .filter(r -> r.level() == CompatLevel.BLOCK)
                .map(r -> r.ruleCode() + "：" + r.message())
                .toList();
    }
}
