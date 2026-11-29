package io.mockx.exception;

import io.mockx.common.error.CommonErrorCodeEnum;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Bilingual completeness check for error code messages: each error code's messageKey (error.<code>)
 * must exist in both the zh-CN and en-US language resources (per the standard: completeness is part of project checks).
 */
class ErrorMessageKeysTest {

    private static final Locale ZH_CN = Locale.SIMPLIFIED_CHINESE;
    private static final Locale EN_US = Locale.US;

    @Test
    void everyErrorCodeHasBilingualMessages() {
        List<String> codes = new ArrayList<>();
        for (CommonErrorCodeEnum code : CommonErrorCodeEnum.values()) {
            codes.add(code.code());
        }
        for (MockxErrorCodeEnum code : MockxErrorCodeEnum.values()) {
            codes.add(code.code());
        }

        ResourceBundle zh = ResourceBundle.getBundle("messages", ZH_CN);
        ResourceBundle en = ResourceBundle.getBundle("messages", EN_US);
        List<String> missing = new ArrayList<>();
        for (String code : codes) {
            String key = "error." + code;
            if (!zh.containsKey(key)) {
                missing.add("zh_CN:" + key);
            }
            if (!en.containsKey(key)) {
                missing.add("en_US:" + key);
            }
        }
        assertTrue(missing.isEmpty(), "Missing error code message: " + String.join(", ", missing));
    }

    @Test
    void defaultBundleResolvesCommonCodes() {
        // Default bundle messages must be resolvable (the handler falls back to code() as the default; this assertion guarantees the keys are actually readable)
        ResourceBundle bundle = ResourceBundle.getBundle("messages", ZH_CN);
        assertEquals("用户名或密码错误", bundle.getString("error.COMMON_LOGIN_FAILED"));
        org.junit.jupiter.api.Assertions.assertThrows(MissingResourceException.class,
                () -> bundle.getString("error.NOT_FOUND"));
    }
}
