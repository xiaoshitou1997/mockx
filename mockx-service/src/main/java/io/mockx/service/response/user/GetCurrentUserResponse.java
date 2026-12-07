package io.mockx.service.response.user;

import io.mockx.service.response.permission.GetNavigationEntryResponse;
import io.mockx.service.enums.UserStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(description = "当前登录用户信息响应载体")
public record GetCurrentUserResponse(
        @Schema(description = "用户主键 ID") Long id,
        @Schema(description = "登录用户名") String username,
        @Schema(description = "用户显示姓名") String name,
        @Schema(description = "用户所属角色名称") String role,
        @Schema(description = "账号状态，取值 ENABLED/DISABLED") UserStatusEnum status,
        @Schema(description = "账号创建时间") Instant createdAt,
        @Schema(description = "角色解析后的权限点编码列表，按字典序排列") List<String> permissions,
        @Schema(description = "该角色可见的导航入口列表") List<GetNavigationEntryResponse> navigation) {
}
