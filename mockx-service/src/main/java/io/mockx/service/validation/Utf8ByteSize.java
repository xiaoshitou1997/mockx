package io.mockx.service.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;



@Documented
@Target({ ElementType.FIELD, ElementType.PARAMETER })
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = Utf8ByteSizeValidator.class)
public @interface Utf8ByteSize {

    int max();

    String message() default "{validation.common.utf8ByteSize.size}";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
