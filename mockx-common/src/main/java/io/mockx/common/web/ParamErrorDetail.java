package io.mockx.common.web;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 入口校验失败的字段级明细：字段名保留 API 契约标识，提示按请求 locale 渲染。
 * 以列表放统一包络 {@code data}，供前端定位到具体字段。
 */
@Data
@AllArgsConstructor
public class ParamErrorDetail {

    private String field;
    private String message;
}
