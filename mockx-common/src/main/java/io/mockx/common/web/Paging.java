package io.mockx.common.web;

import lombok.Data;

/**
 * 列表入参基类（skills 立法：java-guide「列表机制分层各归其位」）：
 * 分页字段、归一 setter 与常量一次声明全继承，业务字段平铺子类。
 * 页码 1 基、size 上限 100；排序不入 API 入参（后端定序，默认 order by id desc）。
 */
@Data
public class Paging {

    public static final int DEFAULT_PAGE_NUMBER = 1;
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;

    private Integer pageNumber;
    private Integer pageSize;

    public void setPageNumber(Integer pageNumber) {
        this.pageNumber = normalizePageNumber(pageNumber);
    }

    public void setPageSize(Integer pageSize) {
        this.pageSize = normalizePageSize(pageSize);
    }

    public int safePageNumber() {
        return normalizePageNumber(pageNumber);
    }

    public int safePageSize() {
        return normalizePageSize(pageSize);
    }

    private static int normalizePageNumber(Integer value) {
        return (value == null || value < 1) ? DEFAULT_PAGE_NUMBER : value;
    }

    private static int normalizePageSize(Integer value) {
        return (value == null || value < 1) ? DEFAULT_PAGE_SIZE : Math.min(value, MAX_PAGE_SIZE);
    }
}
