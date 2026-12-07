package io.mockx.service.response.permission;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

import io.mockx.service.response.permission.PermissionNode;

@Schema(description = "权限点树响应载体")
public record GetPermissionTreeResponse(
        @Schema(description = "树根节点列表，即顶层目录节点") List<PermissionNode> roots) {
}
