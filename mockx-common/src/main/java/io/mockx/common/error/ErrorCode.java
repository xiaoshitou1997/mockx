package io.mockx.common.error;

import io.mockx.common.i18n.LocaleKeys;
import org.springframework.http.HttpStatus;

public interface ErrorCode extends Localizable {
    HttpStatus getStatus();
    int getCode();

    @Override
    default String getLocaleKey() {
        return LocaleKeys.baseKey("error", (Enum<?>) this);
    }

    default String getMessage() {
        return getLocaleKey() + ".message";
    }
}
