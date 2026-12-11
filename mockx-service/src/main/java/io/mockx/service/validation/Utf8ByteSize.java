package io.mockx.service.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * UTF-8 字节数上限：校验的是输入明文的<b>字节数</b>而非字符数。
 * 入库前有变换的字段（密码哈希等）按字节消耗算法上限——bcrypt 输入硬上限 72 字节，
 * 而 {@code @Size(max=64)} 是字符数：多字节输入（如 64 个汉字 = 192 字节）能通过字符校验，
 * 却在编码阶段抛异常炸成 500（2026-12-11 实证）。字符档与字节档是两道独立的墙。
 */
@Documented
@Target({ ElementType.FIELD, ElementType.PARAMETER })
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = Utf8ByteSizeValidator.class)
public @interface Utf8ByteSize {

    int max();

    String message() default "{validation.common.utf8ByteSize}";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
