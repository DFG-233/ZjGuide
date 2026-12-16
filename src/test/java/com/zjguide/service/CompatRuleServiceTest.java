package com.zjguide.service;

import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.CompatRule;
import com.zjguide.domain.mapper.CompatRuleMapper;
import com.zjguide.service.dto.CompatRuleView;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 规则管理业务测试：阈值/文案/启停校验、防注入与不存在规则处理。
 */
@ExtendWith(MockitoExtension.class)
class CompatRuleServiceTest {

    @Mock
    private CompatRuleMapper mapper;

    @InjectMocks
    private CompatRuleService service;

    private CompatRule rule(String code) {
        CompatRule rule = new CompatRule();
        rule.setId(1L);
        rule.setCode(code);
        rule.setLevel("WARN");
        rule.setCond("{}");
        rule.setMessageTemplate("提醒");
        rule.setEnabled(1);
        return rule;
    }

    @Test
    void listShouldSortByCode() {
        when(mapper.selectList(any())).thenReturn(List.of(rule("FR-CP-11"), rule("FR-CP-01")));
        List<CompatRuleView> views = service.list();
        assertEquals(2, views.size());
        // 排序由数据库 orderByAsc 完成；这里断言 Service 原样映射，不改动顺序
        assertEquals("FR-CP-11", views.get(0).code());
        assertEquals("FR-CP-01", views.get(1).code());
    }

    @Test
    void updateCondShouldPersist() {
        CompatRule rule = rule("FR-CP-09");
        when(mapper.selectOne(any())).thenReturn(rule);
        CompatRuleView view = service.updateCond("FR-CP-09", "{\"minScore2K\":60}");
        assertEquals("{\"minScore2K\":60}", view.cond());
        ArgumentCaptor<CompatRule> captor = ArgumentCaptor.forClass(CompatRule.class);
        verify(mapper).updateById(captor.capture());
        assertEquals("{\"minScore2K\":60}", captor.getValue().getCond());
    }

    @Test
    void invalidJsonCondShouldReject() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.updateCond("FR-CP-09", "not-json"));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getCode());
        verify(mapper, never()).updateById(ArgumentMatchers.<CompatRule>any());
    }

    @Test
    void nonObjectCondShouldReject() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.updateCond("FR-CP-09", "[1,2,3]"));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getCode());
        verify(mapper, never()).updateById(ArgumentMatchers.<CompatRule>any());
    }

    @Test
    void expressionCondShouldReject() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.updateCond("FR-CP-09", "{\"x\":\"${1+1}\"}"));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getCode());
        verify(mapper, never()).updateById(ArgumentMatchers.<CompatRule>any());
    }

    @Test
    void scriptCondShouldReject() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.updateCond("FR-CP-09", "{\"x\":\"javascript:alert(1)\"}"));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getCode());
        verify(mapper, never()).updateById(ArgumentMatchers.<CompatRule>any());
    }

    @Test
    void blankMessageShouldReject() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.updateMessage("FR-CP-09", "   "));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getCode());
        verify(mapper, never()).updateById(ArgumentMatchers.<CompatRule>any());
    }

    @Test
    void updateMessageShouldPersist() {
        CompatRule rule = rule("FR-CP-09");
        when(mapper.selectOne(any())).thenReturn(rule);
        CompatRuleView view = service.updateMessage("FR-CP-09", "新的提醒文案");
        assertEquals("新的提醒文案", view.messageTemplate());
        verify(mapper).updateById(ArgumentMatchers.<CompatRule>any());
    }

    @Test
    void invalidEnabledShouldReject() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.updateEnabled("FR-CP-09", 2));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getCode());
        verify(mapper, never()).updateById(ArgumentMatchers.<CompatRule>any());
    }

    @Test
    void disabledShouldPersist() {
        CompatRule rule = rule("FR-CP-09");
        when(mapper.selectOne(any())).thenReturn(rule);
        CompatRuleView view = service.updateEnabled("FR-CP-09", 0);
        assertEquals(0, view.enabled());
        verify(mapper).updateById(ArgumentMatchers.<CompatRule>any());
    }

    @Test
    void missingRuleShouldThrowNotFound() {
        when(mapper.selectOne(any())).thenReturn(null);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.updateCond("FR-CP-99", "{}"));
        assertEquals(ErrorCode.NOT_FOUND, ex.getCode());
        verify(mapper, never()).updateById(ArgumentMatchers.<CompatRule>any());
    }
}
