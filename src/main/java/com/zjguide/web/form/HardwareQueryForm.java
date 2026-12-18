package com.zjguide.web.form;

import java.math.BigDecimal;
import java.util.List;

/**
 * 硬件列表查询参数。
 *
 * <p>数值型字段用包装类型 + 由 Spring 绑定：格式非法时抛 BindException，
 * 由全局异常处理统一转成 400，不会落到 500。</p>
 */
public class HardwareQueryForm {

    /** 九类之一；为空表示全部类目。 */
    private String category;
    /** 品牌多选，逗号分隔或重复传参。 */
    private List<String> brands;
    private BigDecimal minPrice;
    private BigDecimal maxPrice;
    /** 关键字，命中型号 / 品牌 / 别名；为空表示不限。 */
    private String keyword;
    /** price_asc / price_desc / perf_asc / perf_desc；为空按 ID 升序。 */
    private String sort;
    private Integer page;
    private Integer size;

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public List<String> getBrands() {
        return brands;
    }

    public void setBrands(List<String> brands) {
        this.brands = brands;
    }

    public BigDecimal getMinPrice() {
        return minPrice;
    }

    public void setMinPrice(BigDecimal minPrice) {
        this.minPrice = minPrice;
    }

    public BigDecimal getMaxPrice() {
        return maxPrice;
    }

    public void setMaxPrice(BigDecimal maxPrice) {
        this.maxPrice = maxPrice;
    }

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }

    public String getSort() {
        return sort;
    }

    public void setSort(String sort) {
        this.sort = sort;
    }

    public Integer getPage() {
        return page;
    }

    public void setPage(Integer page) {
        this.page = page;
    }

    public Integer getSize() {
        return size;
    }

    public void setSize(Integer size) {
        this.size = size;
    }
}
