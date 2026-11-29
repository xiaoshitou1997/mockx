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
 * Error code contract checks: code equals the enum constant name, the full set is globally unique,
 * messageKey is derived as error.+code, and HTTP status is non-null
 * (per the standard: uniqueness is verified by unit tests scanning all error code enums; no manual code-range table is maintained).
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
            assertTrue(seen.add(code.code()), "Duplicate error code: " + code.code());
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
        // The common code set must contain the six standard COMMON_* codes; the 404 fallback code with no business owner (COMMON_NOT_FOUND) is an extra
        Set<String> common = new HashSet<>();
        for (CommonErrorCodeEnum code : CommonErrorCodeEnum.values()) {
            common.add(code.code());
        }
        for (String expected : new String[]{
                "COMMON_INTERNAL_ERROR", "COMMON_PARAM_INVALID", "COMMON_UNAUTHORIZED",
                "COMMON_SESSION_EXPIRED", "COMMON_LOGIN_FAILED", "COMMON_FORBIDDEN"}) {
            assertTrue(common.contains(expected), "Missing common error code: " + expected);
        }
    }
}
