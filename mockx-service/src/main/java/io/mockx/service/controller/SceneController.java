package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.common.web.Page;
import io.mockx.service.request.scene.CreateSceneRequest;
import io.mockx.service.response.scene.CreateSceneResponse;
import io.mockx.service.response.scene.GetSceneResponse;
import io.mockx.service.response.scene.ListSceneRow;
import io.mockx.service.request.scene.UpdateSceneRequest;
import io.mockx.service.response.scene.UpdateSceneResponse;
import io.mockx.service.service.SceneService;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;

import io.mockx.service.request.scene.ListScenesRequest;
import org.springframework.web.bind.annotation.ModelAttribute;
import io.swagger.v3.oas.annotations.Operation;


@RestController
@Validated
public class SceneController {

    private final SceneService sceneService;

    public SceneController(SceneService sceneService) {
        this.sceneService = sceneService;
    }

    @Operation(summary = "在 Endpoint 下创建 Scene")
    @PostMapping("/api/endpoints/{endpointId}/scenes")
    @PreAuthorize("hasAuthority('scene:page:create')")
    public Result<CreateSceneResponse> create(@PathVariable Long endpointId,
                                      @Valid @RequestBody CreateSceneRequest request) {
        return Result.success(new CreateSceneResponse(sceneService.create(endpointId, request)));
    }

    @Operation(summary = "查询 Endpoint 下的全部 Scene")
    @GetMapping("/api/endpoints/{endpointId}/scenes")
    @PreAuthorize("hasAuthority('scene:page')")
    public Result<Page<ListSceneRow>> list(@PathVariable Long endpointId) {
        var rows = sceneService.listByEndpoint(endpointId);
        return Result.success(new Page<>(rows, rows.size()));
    }

    @Operation(summary = "分页查询 Endpoint 下的 Scene")
    @GetMapping("/api/endpoints/{endpointId}/scenes/page")
    @PreAuthorize("hasAuthority('scene:page')")
    public Result<Page<ListSceneRow>> page(@PathVariable Long endpointId,
                                                   @Valid @ModelAttribute ListScenesRequest request) {
        return Result.success(sceneService.pageByEndpoint(endpointId, request.getPage(), request.getSize()));
    }

    @Operation(summary = "查询 Scene 详情")
    @GetMapping("/api/scenes/{id}")
    @PreAuthorize("hasAuthority('scene:page')")
    public Result<GetSceneResponse> get(@PathVariable Long id) {
        return Result.success(new GetSceneResponse(sceneService.get(id)));
    }

    @Operation(summary = "更新 Scene")
    @PutMapping("/api/scenes/{id}")
    @PreAuthorize("hasAuthority('scene:page:update')")
    public Result<UpdateSceneResponse> update(@PathVariable Long id, @Valid @RequestBody UpdateSceneRequest request) {
        return Result.success(new UpdateSceneResponse(sceneService.update(id, request)));
    }

    @Operation(summary = "删除 Scene")
    @DeleteMapping("/api/scenes/{id}")
    @PreAuthorize("hasAuthority('scene:page:delete')")
    public Result<Void> delete(@PathVariable Long id) {
        sceneService.delete(id);
        return Result.success();
    }
}
