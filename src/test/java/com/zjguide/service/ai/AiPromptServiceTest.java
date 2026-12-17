package com.zjguide.service.ai;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zjguide.common.BusinessException;
import com.zjguide.domain.entity.AiPrompt;
import com.zjguide.domain.mapper.AiPromptMapper;
import com.zjguide.service.ai.dto.AiPromptSaveRequest;
import com.zjguide.service.ai.dto.AiPromptView;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AI 提示词版本服务测试（A07）。
 */
@SpringBootTest
@Transactional
class AiPromptServiceTest {

    private static final String PARSE_CONTENT = "自定义解析提示词：只输出 JSON，包含 budget 与 purpose 字段。";
    private static final String PARSE_CONTENT_2 = "第二个解析提示词：只输出 JSON，包含 budget 与 purpose 与 confidence 字段。";

    @Autowired
    private AiPromptService promptService;

    @Autowired
    private AiPromptMapper promptMapper;

    private AiPromptSaveRequest request(String code, String content) {
        AiPromptSaveRequest req = new AiPromptSaveRequest();
        req.setCode(code);
        req.setContent(content);
        return req;
    }

    private void disableAll(String code) {
        promptMapper.selectList(Wrappers.<AiPrompt>lambdaQuery().eq(AiPrompt::getCode, code))
                .forEach(p -> {
                    p.setEnabled(0);
                    promptMapper.updateById(p);
                });
    }

    @Test
    void seededPromptsShouldBeListed() {
        List<AiPromptView> all = promptService.list(null);
        assertTrue(all.stream().anyMatch(p -> "PARSE".equals(p.code()) && p.version() == 1));
        assertTrue(all.stream().anyMatch(p -> "EXPLAIN".equals(p.code()) && p.version() == 1));

        List<AiPromptView> parseOnly = promptService.list("PARSE");
        assertTrue(parseOnly.stream().allMatch(p -> "PARSE".equals(p.code())));
        assertTrue(parseOnly.size() >= 1);
    }

    @Test
    void createShouldIncrementVersionAndStayDisabled() {
        AiPromptView first = promptService.createVersion(request("PARSE", PARSE_CONTENT));
        AiPromptView second = promptService.createVersion(request("EXPLAIN", PARSE_CONTENT_2));

        assertEquals(0, first.enabled());
        assertEquals(0, second.enabled());
        assertEquals(first.version() + 1, promptService.createVersion(request("PARSE", PARSE_CONTENT_2)).version());
        assertEquals(PARSE_CONTENT.trim(), promptService.get(first.id()).content());
    }

    @Test
    void contentShouldBeTrimmed() {
        AiPromptView view = promptService.createVersion(request("PARSE", "  " + PARSE_CONTENT + "  "));
        assertEquals(PARSE_CONTENT, view.content());
        assertEquals(PARSE_CONTENT.length(), view.contentLength());
    }

    @Test
    void enableShouldLeaveOnlyOneActivePerCode() {
        AiPromptView first = promptService.createVersion(request("PARSE", PARSE_CONTENT));
        AiPromptView second = promptService.createVersion(request("PARSE", PARSE_CONTENT_2));

        promptService.enable(first.id());
        AiPromptView active = promptService.enable(second.id());
        assertEquals(1, active.enabled());

        long activeCount = promptMapper.selectList(Wrappers.<AiPrompt>lambdaQuery()
                .eq(AiPrompt::getCode, "PARSE").eq(AiPrompt::getEnabled, 1)).size();
        assertEquals(1, activeCount);
    }

    @Test
    void rollbackShouldReactivateOlderVersion() {
        AiPromptView first = promptService.createVersion(request("PARSE", PARSE_CONTENT));
        AiPromptView second = promptService.createVersion(request("PARSE", PARSE_CONTENT_2));
        promptService.enable(first.id());
        promptService.enable(second.id());

        AiPromptView rolledBack = promptService.enable(first.id());

        assertEquals(1, rolledBack.enabled());
        assertEquals(PARSE_CONTENT, promptService.getActiveContent("PARSE"));
    }

    @Test
    void getActiveContentShouldReturnDefaultWhenNoneEnabled() {
        disableAll("PARSE");
        assertEquals(AiPromptDefaults.PARSE, promptService.getActiveContent("PARSE"));
    }

    @Test
    void getActiveContentShouldReturnActiveVersion() {
        AiPromptView created = promptService.createVersion(request("PARSE", PARSE_CONTENT));
        promptService.enable(created.id());

        assertEquals(PARSE_CONTENT, promptService.getActiveContent("PARSE"));
        assertNotEquals(AiPromptDefaults.PARSE, promptService.getActiveContent("PARSE"));
    }

    @Test
    void invalidCodeShouldBeRejected() {
        assertThrows(BusinessException.class, () -> promptService.createVersion(request("UNKNOWN", PARSE_CONTENT)));
        assertThrows(BusinessException.class, () -> promptService.list("UNKNOWN"));
        assertThrows(BusinessException.class, () -> promptService.getActiveContent("UNKNOWN"));
    }

    @Test
    void invalidContentShouldBeRejected() {
        assertThrows(BusinessException.class, () -> promptService.createVersion(request("PARSE", "   ")));
        assertThrows(BusinessException.class, () -> promptService.createVersion(request("PARSE", "太短")));
        assertThrows(BusinessException.class, () -> promptService.createVersion(request("PARSE", "x".repeat(8001))));
    }

    @Test
    void parseContentShouldRequireKeyFields() {
        assertThrows(BusinessException.class, () -> promptService.createVersion(request("PARSE", "这是一段没有要求输出格式的普通文本内容。")));
        assertThrows(BusinessException.class, () -> promptService.createVersion(request("PARSE", "只输出 JSON，但没有字段说明的内容。")));
        assertThrows(BusinessException.class, () -> promptService.createVersion(request("PARSE", "只输出 JSON，包含 budget 但没有用途字段的内容。")));
        AiPromptView ok = promptService.createVersion(request("PARSE", "只输出 JSON，包含 budget 与 purpose 两个字段的说明内容。"));
        assertEquals(0, ok.enabled());
    }

    @Test
    void missingIdShouldReturn404() {
        assertThrows(BusinessException.class, () -> promptService.get(999999L));
        assertThrows(BusinessException.class, () -> promptService.enable(999999L));
    }
}
