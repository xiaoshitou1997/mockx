package io.mockx.util;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

/**
 * 分页参数钳制：page 从 1 计，page/size 下限均为 1，size 上限 100。
 * 下限防止 size=0 / page<1 直透 PageRequest.of 触发 IllegalArgumentException → 500（功能性 bug，EDGE-02）；
 * 上限防止 size=999999 变相无界全表拖取（列表查询必须有界）。
 */
public final class PageUtils {

    /** 单页数量上限：与 RequestLogService.MAXIMUM_PAGE_SIZE 同口径。 */
    public static final int MAX_PAGE_SIZE = 100;

    private PageUtils() {
    }

    public static PageRequest of(long page, long size, Sort sort) {
        long safePage = Math.max(1, page);
        long safeSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        return PageRequest.of((int) (safePage - 1), (int) safeSize, sort);
    }
}
