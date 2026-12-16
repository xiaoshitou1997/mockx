package io.mockx.service.entity.enums;

import io.mockx.common.error.Localizable;
import io.mockx.common.i18n.LocaleKeys;



public enum WorkspaceMemberRoleEnum implements Localizable {
    EDITOR(2),
    VIEWER(1);

    private final int rank;

    WorkspaceMemberRoleEnum(int rank) {
        this.rank = rank;
    }

    @Override
    public String getLocaleKey() {
        return LocaleKeys.baseKey("dict", this);
    }

    public boolean allows(WorkspaceMemberRoleEnum required) {
        return this.rank >= required.rank;
    }
}
