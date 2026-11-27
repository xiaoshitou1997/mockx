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
 * 错误码文案双语齐备检查：每个错误码的 messageKey（error.<code>）
 * 必须在 zh-CN 与 en-US 两份语言资源中同时存在（规范：完整性纳入项目检查）。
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
        assertTrue(missing.isEmpty(), "错误码文案缺失: " + String.join(", ", missing));
    }

    @Test
    void defaultBundleResolvesCommonCodes() {
        // 默认包络文案可解析（handler 兜底用 code() 作默认值，此断言保证 keys 实际可读）
        ResourceBundle bundle = ResourceBundle.getBundle("messages", ZH_CN);
        assertEquals("用户名或密码错误", bundle.getString("error.COMMON_LOGIN_FAILED"));
        org.junit.jupiter.api.Assertions.assertThrows(MissingResourceException.class,
                () -> bundle.getString("error.NOT_FOUND"));
    }
}
