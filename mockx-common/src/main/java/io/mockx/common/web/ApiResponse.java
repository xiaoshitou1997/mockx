package io.mockx.common.web;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 统一响应包络：{@code code}/{@code message}/{@code data}。
 * {@code code} 为字符串契约标识——成功 {@value #SUCCESS_CODE}，失败取错误码枚举的 {@code code()}
 * （等于枚举常量名）；成功路径 Controller 直接返回 VO，业务错误经全局异常处理器统一映射包络。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ApiResponse<T> {

    public static final String SUCCESS_CODE = "OK";
    public static final String SUCCESS_MESSAGE = "ok";

    private String code;
    private String message;
    private T data;

    public static <T> ApiResponse<T> ok() {
        return new ApiResponse<>(SUCCESS_CODE, SUCCESS_MESSAGE, null);
    }

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(SUCCESS_CODE, SUCCESS_MESSAGE, data);
    }

    public static <T> ApiResponse<T> error(String code, String message) {
        return new ApiResponse<>(code, message, null);
    }
}
