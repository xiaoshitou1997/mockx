package io.mockx.controller;

import io.mockx.ApiResponse;
import io.mockx.enums.Permission;
import io.mockx.security.RequirePermission;
import io.mockx.dto.PageResult;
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
    public ApiResponse<List<SceneView>> list(@PathVariable Long endpointId) {
        return ApiResponse.ok(sceneService.listByEndpoint(endpointId));
    }

    @GetMapping("/api/endpoints/{endpointId}/scenes/page")
    @RequirePermission(Permission.SERVER_VIEW)
    public ApiResponse<PageResult<SceneView>> page(@PathVariable Long endpointId,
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
