package io.mockx.enums;

import io.mockx.common.i18n.I18nEnum;

import java.util.Locale;

public enum MatchResult implements I18nEnum {
    MATCHED,
    DEFAULT,
    MISS;

    @Override
    public String messageKey() {
        return "status.match_result." + name().toLowerCase(Locale.ROOT);
    }
}
