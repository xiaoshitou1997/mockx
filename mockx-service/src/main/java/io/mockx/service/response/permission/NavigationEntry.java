package io.mockx.service.response.permission;

import io.swagger.v3.oas.annotations.media.Schema;


@Schema(description = "前端导航入口载体")
public record NavigationEntry(
        @Schema(description = "权限点编码，即页面型权限点的唯一标识") String code,
        @Schema(description = "前端路由路径") String route,
        @Schema(description = "导航文案的国际化键") String labelKey,
        @Schema(description = "导航图标的标识键") String iconKey,
        @Schema(description = "所属菜单分组目录的国际化键") String groupLabelKey) {
}
