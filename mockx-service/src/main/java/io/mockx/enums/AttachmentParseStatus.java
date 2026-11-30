package io.mockx.enums;

import io.mockx.common.i18n.I18nEnum;

import java.util.Locale;

public enum AttachmentParseStatus implements I18nEnum {
    PENDING,
    PARSING,
    READY,
    FAILED;

    @Override
    public String messageKey() {
        return "status.attachment_parse_status." + name().toLowerCase(Locale.ROOT);
    }
}
