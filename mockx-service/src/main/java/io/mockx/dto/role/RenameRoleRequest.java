package io.mockx.dto.role;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 角色重命名/改描述请求。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RenameRoleRequest {

    @NotBlank(message = "{validation.role.name.notBlank}")
    @Size(max = 64, message = "{validation.role.name.size}")
    private String name;

    private String description;
}
