package io.mockx.common.web;

import java.util.List;

public record Page<T>(List<T> items, long total) {

    public Page {
        items = items == null ? List.of() : List.copyOf(items);
    }

    public static <T> Page<T> empty() {
        return new Page<>(List.of(), 0);
    }
}
