package io.mockx.common.error;

import org.springframework.http.HttpStatus;

public interface ErrorCode {

    HttpStatus status();

    String code();

    default String messageKey() {
        return "error." + code();
    }
}
