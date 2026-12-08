package io.mockx.common.util;

import io.mockx.common.web.PageQuery;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

public final class PageUtils {

    public static final int MAX_PAGE_SIZE = 100;

    private PageUtils() {
    }

    public static PageRequest of(Integer page, Integer size, Sort sort) {
        int safePage = page == null ? PageQuery.DEFAULT_PAGE : Math.max(PageQuery.DEFAULT_PAGE, page);
        int safeSize = size == null ? PageQuery.DEFAULT_SIZE : Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        return PageRequest.of(safePage - 1, safeSize, sort);
    }

    public static PageRequest of(long page, long size, Sort sort) {
        int safePage = (int) Math.max(PageQuery.DEFAULT_PAGE, page);
        int safeSize = (int) Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        return PageRequest.of(safePage - 1, safeSize, sort);
    }

    public static PageRequest of(long page, long size) {
        return of(page, size, Sort.unsorted());
    }
}
