package io.mockx.service.validation;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 字节档独立于字符档：@Size(max=64 字符) 放行的多字节输入必须被 72 字节墙拦下。 */
class Utf8ByteSizeValidatorTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    static class Bean {
        @Utf8ByteSize(max = 72)
        final String value;

        Bean(String value) {
            this.value = value;
        }
    }

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    private boolean valid(String value) {
        return validator.validate(new Bean(value)).isEmpty();
    }

    @Test
    void passAtSeventyTwoUtf8Bytes() {
        assertTrue(valid("测".repeat(24)), "24 个汉字 = 72 字节整，应放行");
        assertTrue(valid("a".repeat(72)), "72 个 ASCII 字符应放行");
    }

    @Test
    void failBeyondSeventyTwoUtf8Bytes() {
        assertFalse(valid("测".repeat(25)), "25 个汉字 = 75 字节，必须拦截");
        assertFalse(valid("a".repeat(73)));
    }

    @Test
    void charLimitAloneCannotGuardBytes() {
        String chars = "测".repeat(64);
        assertTrue(chars.length() <= 64, "64 字符在 @Size(max=64) 内");
        assertFalse(valid(chars), "同一输入 192 字节，必须被字节墙拦下");
    }

    @Test
    void nullIsValid() {
        assertTrue(valid(null), "空缺由 @NotBlank 另行把守");
    }
}
