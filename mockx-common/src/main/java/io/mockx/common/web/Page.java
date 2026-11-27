package io.mockx.common.web;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 列表端点固定分页结构（与 {@link ApiResponse} 同级的固定通用结构）：
 * 字段固定 {@code rows}/{@code total}，包络 {@code data} 直接为本结构；
 * 行元素按 {@code ${Action}${Entity}Row} 命名（存量 View 后缀按偏离链记录）。
 * {@code Pageable}/Spring {@code Page<T>} 止步 Service 内部，本结构不出 Service 之外的形态约定由列表端点直接返回。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Page<T> {

    private List<T> rows;
    private long total;
}
