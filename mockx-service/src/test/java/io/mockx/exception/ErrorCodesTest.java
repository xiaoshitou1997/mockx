package io.mockx.exception;

import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.common.error.ErrorCode;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 错误码契约校验：code 等于枚举常量名、全集唯一、messageKey 按 error.+code 派生、
 * HTTP 状态非空（规范：唯一性由单元测试扫描全部错误码枚举校验，不设人工号段表）。
 */
class ErrorCodesTest {

    private static final List<ErrorCode> ALL_CODES = new ArrayList<>();

    static {
        for (CommonErrorCodeEnum code : CommonErrorCodeEnum.values()) {
            ALL_CODES.add(code);
        }
        for (MockxErrorCodeEnum code : MockxErrorCodeEnum.values()) {
            ALL_CODES.add(code);
        }
    }

    @Test
    void codeEqualsEnumConstantName() {
        for (CommonErrorCodeEnum code : CommonErrorCodeEnum.values()) {
            assertEquals(code.name(), code.code(), code.name());
        }
        for (MockxErrorCodeEnum code : MockxErrorCodeEnum.values()) {
            assertEquals(code.name(), code.code(), code.name());
        }
    }

    @Test
    void codesAreGloballyUnique() {
        Set<String> seen = new HashSet<>();
        for (ErrorCode code : ALL_CODES) {
            assertTrue(seen.add(code.code()), "重复错误码: " + code.code());
        }
    }

    @Test
    void messageKeyIsDerivedFromCode() {
        for (ErrorCode code : ALL_CODES) {
            assertEquals("error." + code.code(), code.messageKey(), code.code());
        }
    }

    @Test
    void httpStatusIsPresent() {
        for (ErrorCode code : ALL_CODES) {
            assertNotNull(code.status(), code.code());
        }
    }

    @Test
    void commonEnumCarriesTheSharedCodes() {
        // 公共码全集必须包含六个标准 COMMON_* 码；无业务归属的 404 兜底码（COMMON_NOT_FOUND）为附加项
        Set<String> common = new HashSet<>();
        for (CommonErrorCodeEnum code : CommonErrorCodeEnum.values()) {
            common.add(code.code());
        }
        for (String expected : new String[]{
                "COMMON_INTERNAL_ERROR", "COMMON_PARAM_INVALID", "COMMON_UNAUTHORIZED",
                "COMMON_SESSION_EXPIRED", "COMMON_LOGIN_FAILED", "COMMON_FORBIDDEN"}) {
            assertTrue(common.contains(expected), "缺少公共错误码: " + expected);
        }
    }
}
