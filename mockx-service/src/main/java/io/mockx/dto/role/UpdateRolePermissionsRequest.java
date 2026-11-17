package io.mockx.dto.role;

import lombok.Data;

import javax.validation.constraints.NotNull;
import java.util.List;

@Data
public class UpdateRolePermissionsRequest {
    @NotNull
    private List<String> permissions;
}
