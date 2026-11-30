package io.mockx.util;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

public final class PageUtils {

    public static final int MAX_PAGE_SIZE = 100;

    private PageUtils() {
    }

    public static PageRequest of(long page, long size, Sort sort) {
        long safePage = Math.max(1, page);
        long safeSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        return PageRequest.of((int) (safePage - 1), (int) safeSize, sort);
    }
}
