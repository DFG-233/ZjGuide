package com.zjguide.service;

import com.zjguide.common.BusinessException;
import com.zjguide.common.ErrorCode;
import com.zjguide.domain.entity.Build;
import com.zjguide.domain.mapper.BuildMapper;
import com.zjguide.service.dto.BuildPlazaPage;
import com.zjguide.web.form.BuildPlazaQueryForm;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * B07 方案广场服务测试：公开范围、来源/价格筛选、分页与参数校验。
 */
@SpringBootTest
@Transactional
class BuildPlazaServiceTest {

    @Autowired
    private BuildService buildService;
    @Autowired
    private BuildMapper buildMapper;

    @Test
    void shouldReturnOnlyPublicUserBuilds() {
        newBuild("公开手工", "MANUAL", 1, "1000.00");
        newBuild("公开AI", "AI", 1, "2000.00");
        newBuild("预置方案", "PRESET", 1, "3000.00");
        newBuild("草稿", "MANUAL", 0, "500.00");
        newBuild("下架", "MANUAL", 2, "600.00");

        BuildPlazaPage page = buildService.listPublic(new BuildPlazaQueryForm(null, null, null, 1, 10));

        assertEquals(2, page.total());
        assertEquals(2, page.items().size());
        assertTrue(page.items().stream().noneMatch(item -> "PRESET".equals(item.source())));
    }

    @Test
    void shouldFilterBySourceAndPrice() {
        newBuild("手工低价", "MANUAL", 1, "1000.00");
        newBuild("手工高价", "MANUAL", 1, "2500.00");
        newBuild("AI中价", "AI", 1, "1500.00");

        BuildPlazaPage page = buildService.listPublic(new BuildPlazaQueryForm(
                "MANUAL", new BigDecimal("1000"), new BigDecimal("2000"), 1, 10));

        assertEquals(1, page.total());
        assertEquals("手工低价", page.items().get(0).title());
    }

    @Test
    void shouldPaginatePublicBuilds() {
        newBuild("方案1", "MANUAL", 1, "1000.00");
        newBuild("方案2", "AI", 1, "2000.00");
        newBuild("方案3", "MANUAL", 1, "3000.00");

        BuildPlazaPage page = buildService.listPublic(new BuildPlazaQueryForm(null, null, null, 2, 2));

        assertEquals(3, page.total());
        assertEquals(2, page.totalPages());
        assertEquals(2, page.page());
        assertEquals(1, page.items().size());
    }

    @Test
    void invalidSourceShouldReturnBadRequest() {
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> buildService.listPublic(new BuildPlazaQueryForm(
                        "PRESET", null, null, 1, 10))).getCode());
    }

    @Test
    void invalidPriceRangeShouldReturnBadRequest() {
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> buildService.listPublic(new BuildPlazaQueryForm(
                        null, new BigDecimal("2000"), new BigDecimal("1000"), 1, 10))).getCode());
    }

    private Long newBuild(String title, String source, int status, String price) {
        Build build = new Build();
        build.setUserId(1L);
        build.setTitle(title);
        build.setSource(source);
        build.setTotalPrice(new BigDecimal(price));
        build.setStatus(status);
        build.setShareCode(Build.newShareCode());
        build.setCreatedAt(LocalDateTime.now());
        build.setUpdatedAt(LocalDateTime.now());
        buildMapper.insert(build);
        return build.getId();
    }
}
