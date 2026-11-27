package io.mockx.controller;

import io.mockx.common.web.ApiResponse;
import io.mockx.enums.Permission;
import io.mockx.security.RequirePermission;
import io.mockx.common.web.Page;
import io.mockx.dto.scene.CreateSceneRequest;
import io.mockx.dto.scene.SceneView;
import io.mockx.dto.scene.UpdateSceneRequest;
import io.mockx.service.SceneService;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@RestController
public class SceneController {

    private final SceneService sceneService;

    public SceneController(SceneService sceneService) {
        this.sceneService = sceneService;
    }

    @PostMapping("/api/endpoints/{endpointId}/scenes")
    @RequirePermission(Permission.SCENE_MANAGE)
    public ApiResponse<SceneView> create(@PathVariable Long endpointId,
                                         @Valid @RequestBody CreateSceneRequest request) {
        return ApiResponse.ok(sceneService.create(endpointId, request));
    }

    @GetMapping("/api/endpoints/{endpointId}/scenes")
    @RequirePermission(Permission.SERVER_VIEW)
    public ApiResponse<Page<SceneView>> list(@PathVariable Long endpointId) {
        // 子资源全量列表包固定分页结构（rows 全量、total=rows.size()，规模受业务约束，分页豁免见 HLD）
        var rows = sceneService.listByEndpoint(endpointId);
        return ApiResponse.ok(new Page<>(rows, rows.size()));
    }

    @GetMapping("/api/endpoints/{endpointId}/scenes/page")
    @RequirePermission(Permission.SERVER_VIEW)
    public ApiResponse<Page<SceneView>> page(@PathVariable Long endpointId,
                                                   @RequestParam(defaultValue = "1") long page,
                                                   @RequestParam(defaultValue = "10") long size) {
        return ApiResponse.ok(sceneService.pageByEndpoint(endpointId, page, size));
    }

    @GetMapping("/api/scenes/{id}")
    @RequirePermission(Permission.SERVER_VIEW)
    public ApiResponse<SceneView> get(@PathVariable Long id) {
        return ApiResponse.ok(sceneService.get(id));
    }

    @PutMapping("/api/scenes/{id}")
    @RequirePermission(Permission.SCENE_MANAGE)
    public ApiResponse<SceneView> update(@PathVariable Long id, @Valid @RequestBody UpdateSceneRequest request) {
        return ApiResponse.ok(sceneService.update(id, request));
    }

    @DeleteMapping("/api/scenes/{id}")
    @RequirePermission(Permission.SCENE_MANAGE)
    public ApiResponse<Void> delete(@PathVariable Long id) {
        sceneService.delete(id);
        return ApiResponse.ok();
    }
}
