package io.mockx.enums;

import io.mockx.common.i18n.I18nEnum;

import java.util.Locale;

public enum WorkspaceMemberRole implements I18nEnum {
    EDITOR(2),
    VIEWER(1);

    private final int rank;

    WorkspaceMemberRole(int rank) {
        this.rank = rank;
    }

    @Override
    public String messageKey() {
        return "status.workspace_member_role." + name().toLowerCase(Locale.ROOT);
    }

    public boolean allows(WorkspaceMemberRole required) {
        return this.rank >= required.rank;
    }
}
