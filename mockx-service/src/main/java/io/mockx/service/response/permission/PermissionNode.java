package io.mockx.service.response.permission;

import io.swagger.v3.oas.annotations.media.Schema;


@Schema(description = "权限树节点载体")
public record PermissionNode(
        @Schema(description = "权限点编码，全局唯一") String code,
        @Schema(description = "父节点权限点编码，根节点为空") String parentCode,
        @Schema(description = "节点类型，取值 DIRECTORY/PAGE/ACTION") String nodeType,
        @Schema(description = "同级排序序号，升序展示") int sortOrder,
        @Schema(description = "页面型节点的前端路由路径，其他类型为空") String routePath,
        @Schema(description = "节点文案的国际化键") String labelKey,
        @Schema(description = "节点图标的标识键") String iconKey,
        @Schema(description = "子节点列表，叶子节点为空列表") java.util.List<PermissionNode> children) {
}
