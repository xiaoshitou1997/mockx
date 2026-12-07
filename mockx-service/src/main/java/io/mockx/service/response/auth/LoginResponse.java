package io.mockx.service.response.auth;

import io.mockx.service.response.permission.GetNavigationEntryResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.ToString;

import java.util.List;


@Schema(description = "登录成功响应载体，返回会话令牌与用户权限上下文")
@Data
@AllArgsConstructor
public class LoginResponse {
    @Schema(description = "会话令牌，同时写入响应 Cookie")
    @ToString.Exclude
    private String token;
    @Schema(description = "用户主键 ID")
    private Long userId;
    @Schema(description = "登录用户名")
    private String username;
    @Schema(description = "用户显示姓名")
    private String name;
    @Schema(description = "用户所属角色名称")
    private String role;
    @Schema(description = "角色解析后的权限点编码列表，按字典序排列")
    private List<String> permissions;

    @Schema(description = "该角色可见的导航入口列表")
    private List<GetNavigationEntryResponse> navigation;
}
