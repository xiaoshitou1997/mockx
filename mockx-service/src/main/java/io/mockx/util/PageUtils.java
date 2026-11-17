package io.mockx.util;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

/**
 * 分页参数钳制：page 从 1 计，page/size 下限均为 1。
 * 防止 size=0 / page<1 直透 PageRequest.of 触发 IllegalArgumentException → 500（功能性 bug，EDGE-02）。
 */
public final class PageUtils {

    private PageUtils() {
    }

    public static PageRequest of(long page, long size, Sort sort) {
        long safePage = Math.max(1, page);
        long safeSize = Math.max(1, size);
        return PageRequest.of((int) (safePage - 1), (int) safeSize, sort);
    }
}
