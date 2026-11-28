package io.mockx.dto.role;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** 创建自定义角色请求：权限编码取值域在 Service 校验（44003）。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateRoleRequest {

    @NotBlank(message = "{validation.role.name.notBlank}")
    @Size(max = 64, message = "{validation.role.name.size}")
    private String name;

    private String description;

    private List<String> permissions;
}
