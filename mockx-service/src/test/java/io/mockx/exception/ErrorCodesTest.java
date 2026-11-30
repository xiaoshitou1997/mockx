package io.mockx.exception;

import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.common.error.ErrorCode;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ErrorCodesTest {

    private static final List<ErrorCode> ALL_CODES = new ArrayList<>();
    private static final Properties ZH = loadBundle("messages_zh_CN.properties");
    private static final Properties EN = loadBundle("messages_en_US.properties");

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
            assertThat(code.code()).as(code.name()).isEqualTo(code.name());
        }
        for (MockxErrorCodeEnum code : MockxErrorCodeEnum.values()) {
            assertThat(code.code()).as(code.name()).isEqualTo(code.name());
        }
    }

    @Test
    void codesAreGloballyUnique() {
        Set<String> seen = new HashSet<>();
        for (ErrorCode code : ALL_CODES) {
            assertThat(seen.add(code.code())).as("Duplicate error code: " + code.code()).isTrue();
        }
    }

    @Test
    void messageKeyIsDerivedFromCode() {
        for (ErrorCode code : ALL_CODES) {
            assertThat(code.messageKey()).as(code.code()).isEqualTo("error." + code.code());
        }
    }

    @Test
    void httpStatusIsPresent() {
        for (ErrorCode code : ALL_CODES) {
            assertThat(code.status()).as(code.code()).isNotNull();
        }
    }

    @Test
    void commonEnumCarriesTheSharedCodes() {
        Set<String> common = new HashSet<>();
        for (CommonErrorCodeEnum code : CommonErrorCodeEnum.values()) {
            common.add(code.code());
        }
        for (String expected : new String[]{
                "COMMON_INTERNAL_ERROR", "COMMON_PARAM_INVALID", "COMMON_UNAUTHORIZED",
                "COMMON_SESSION_EXPIRED", "COMMON_LOGIN_FAILED", "COMMON_FORBIDDEN"}) {
            assertThat(common.contains(expected)).as("Missing common error code: " + expected).isTrue();
        }
    }

    @Test
    void everyErrorCodeHasBilingualMessage() {
        for (ErrorCode code : ALL_CODES) {
            assertThat(ZH.getProperty(code.messageKey())).as("Missing zh message for " + code.code()).isNotBlank();
            assertThat(EN.getProperty(code.messageKey())).as("Missing en message for " + code.code()).isNotBlank();
        }
    }

    private static final Set<String> DEPRECATED_KEYS = Set.of("error.MOCK_PLAN_INVALID", "error.WORKSPACE_NAME_EMPTY");

    @Test
    void bundleKeysMatchErrorCodeUnion() {
        Set<String> declared = new HashSet<>(DEPRECATED_KEYS);
        for (ErrorCode code : ALL_CODES) {
            declared.add(code.messageKey());
        }
        for (Properties bundle : List.of(ZH, EN)) {
            for (Object key : bundle.keySet()) {
                String name = String.valueOf(key);
                if (name.startsWith("error.")) {
                    assertThat(declared.contains(name)).as("Orphan error key without ErrorCode: " + name).isTrue();
                }
            }
        }
    }

    @Test
    void zhAndEnBundlesCarrySameKeys() {
        assertThat(ZH.keySet()).containsExactlyInAnyOrderElementsOf(EN.keySet());
    }

    private static Properties loadBundle(String name) {
        Properties properties = new Properties();
        try (InputStream in = ErrorCodesTest.class.getClassLoader().getResourceAsStream(name)) {
            assertThat(in).as("Missing bundle: " + name).isNotNull();
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read bundle: " + name, e);
        }
        return properties;
    }
}
