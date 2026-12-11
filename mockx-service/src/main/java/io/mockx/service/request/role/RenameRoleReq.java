package io.mockx.service.request.role;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


@Schema(description = "修改角色名称与描述请求载体")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RenameRoleReq {

    @Schema(description = "角色新名称，必填，最长 64 字符，需全局唯一；系统内置角色禁止修改")
    @NotBlank(message = "{validation.role.name.notBlank}")
    @Size(max = 64, message = "{validation.role.name.size}")
    private String name;

    @Schema(description = "角色描述，选填，最长 255 字符")
    @Size(max = 255, message = "{validation.role.description.size}")
    private String description;
}
