package io.mockx.dto.role;

import lombok.Data;

import jakarta.validation.constraints.NotNull;
import java.util.List;

@Data
public class UpdateRolePermissionsRequest {
    @NotNull(message = "{validation.rolePermissions.permissions.notNull}")
    private List<String> permissions;
}
