package io.mockx.service.request.role;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;


@Schema(description = "创建角色请求载体")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateRoleReq {

    @Schema(description = "角色名称，必填，最长 64 字符，需全局唯一")
    @NotBlank(message = "{validation.role.name.notBlank}")
    @Size(max = 64, message = "{validation.role.name.size}")
    private String name;

    @Schema(description = "角色描述，选填，最长 255 字符")
    @Size(max = 255, message = "{validation.role.description.size}")
    private String description;

    @Schema(description = "授予该角色的权限点编码列表，选填，编码必须已存在")
    private List<String> permissionCodes;
}
