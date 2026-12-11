package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.common.web.PageResp;
import io.mockx.service.request.scene.CreateSceneReq;
import io.mockx.service.request.scene.SceneDryRunReq;
import io.mockx.service.response.scene.CreateSceneResp;
import io.mockx.service.response.scene.GetSceneResp;
import io.mockx.service.response.scene.PageSceneItem;
import io.mockx.service.response.scene.SceneDryRunResp;
import io.mockx.service.request.scene.UpdateSceneReq;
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

import io.mockx.service.request.scene.PageScenesReq;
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
    public Result<CreateSceneResp> create(@PathVariable Long endpointId,
                                      @Valid @RequestBody CreateSceneReq request) {
        return Result.success(sceneService.create(endpointId, request));
    }

    @Operation(summary = "分页查询 Endpoint 下的 Scene")
    @GetMapping("/api/endpoints/{endpointId}/scenes/page")
    @PreAuthorize("hasAuthority('scene:page')")
    public Result<PageResp<PageSceneItem>> page(@PathVariable Long endpointId,
                                                   @Valid @ModelAttribute PageScenesReq request) {
        return Result.success(sceneService.pageByEndpoint(endpointId, request.safePageNumber(), request.safePageSize()));
    }

    @Operation(summary = "查询 Scene 详情")
    @GetMapping("/api/scenes/{id}")
    @PreAuthorize("hasAuthority('scene:page')")
    public Result<GetSceneResp> get(@PathVariable Long id) {
        return Result.success(sceneService.get(id));
    }

    @Operation(summary = "场景试匹配：用样例负载评估匹配结果，不产生真实流量")
    @PostMapping("/api/endpoints/{endpointId}/scenes/dry-run")
    @PreAuthorize("hasAuthority('scene:page')")
    public Result<SceneDryRunResp> dryRun(@PathVariable Long endpointId,
                                          @RequestBody SceneDryRunReq request) {
        return Result.success(sceneService.dryRun(endpointId, request));
    }

    @Operation(summary = "更新 Scene")
    @PutMapping("/api/scenes/{id}")
    @PreAuthorize("hasAuthority('scene:page:update')")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody UpdateSceneReq request) {
        sceneService.update(id, request);
        return Result.success();
    }

    @Operation(summary = "删除 Scene")
    @DeleteMapping("/api/scenes/{id}")
    @PreAuthorize("hasAuthority('scene:page:delete')")
    public Result<Void> delete(@PathVariable Long id) {
        sceneService.delete(id);
        return Result.success();
    }
}
