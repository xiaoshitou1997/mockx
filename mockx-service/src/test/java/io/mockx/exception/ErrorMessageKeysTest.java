package io.mockx.exception;

import io.mockx.common.error.CommonErrorCodeEnum;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

import static org.assertj.core.api.Assertions.assertThat;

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
        assertThat(missing.isEmpty()).as("Missing error code message: " + String.join(", ", missing)).isTrue();
    }

    @Test
    void defaultBundleResolvesCommonCodes() {
        ResourceBundle bundle = ResourceBundle.getBundle("messages", ZH_CN);
        assertThat(bundle.getString("error.COMMON_LOGIN_FAILED")).isEqualTo("用户名或密码错误");
        org.junit.jupiter.api.Assertions.assertThrows(MissingResourceException.class,
                () -> bundle.getString("error.NOT_FOUND"));
    }
}
