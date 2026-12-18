package io.mockx.service.controller;

import io.mockx.common.web.PageResp;
import io.mockx.common.web.Result;
import io.mockx.service.entity.WorkspaceEntity;
import io.mockx.service.entity.UserEntity;
import io.mockx.service.repository.UserRepository;
import io.mockx.service.repository.WorkspaceRepository;
import io.mockx.service.response.admin.AdminWorkspaceItem;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;


/**
 * 管理端工作区监管（/admin-api/workspaces）：全平台工作区只读总览。
 * 红线：只读，不做任何治理写动作（禁用工作区为后续批次）。
 */
@RestController
@RequestMapping("/admin-api/workspaces")
public class AdminWorkspaceController {

    private final WorkspaceRepository workspaceRepository;
    private final UserRepository userRepository;

    public AdminWorkspaceController(WorkspaceRepository workspaceRepository, UserRepository userRepository) {
        this.workspaceRepository = workspaceRepository;
        this.userRepository = userRepository;
    }

    @Operation(summary = "分页检索全平台工作区（只读监管）")
    @GetMapping("/page")
    public Result<PageResp<AdminWorkspaceItem>> page(@RequestParam(defaultValue = "1") int pageNumber,
                                                     @RequestParam(defaultValue = "20") int pageSize,
                                                     @RequestParam(required = false) String keyword) {
        Pageable pageable = PageRequest.of(Math.max(0, pageNumber - 1), Math.min(Math.max(1, pageSize), 100));
        Page<WorkspaceEntity> page = workspaceRepository.searchByKeyword(keyword == null ? "" : keyword, pageable);
        List<Long> ownerIds = page.getContent().stream().map(WorkspaceEntity::getUserId).distinct().toList();
        Map<Long, UserEntity> owners = ownerIds.isEmpty() ? Map.of()
                : userRepository.findByIdIn(ownerIds).stream()
                        .collect(Collectors.toMap(UserEntity::getId, Function.identity()));
        List<AdminWorkspaceItem> items = page.getContent().stream().map(w -> {
            UserEntity owner = owners.get(w.getUserId());
            return new AdminWorkspaceItem(w.getId(), w.getName(),
                    owner == null ? ("#" + w.getUserId()) : owner.getUsername(),
                    owner == null ? "" : owner.getName(), w.getCreatedAt());
        }).toList();
        PageResp<AdminWorkspaceItem> resp = new PageResp<>();
        resp.setPageNumber(page.getNumber() + 1);
        resp.setPageSize(page.getSize());
        resp.setTotal(page.getTotalElements());
        resp.setItems(items);
        return Result.success(resp);
    }
}
