package io.mockx.service.service;

import io.mockx.common.error.Asserts;
import io.mockx.service.entity.UserEntity;
import io.mockx.service.entity.WorkspaceEntity;
import io.mockx.service.entity.enums.AuditActionEnum;
import io.mockx.service.entity.enums.AuditResourceTypeEnum;
import io.mockx.service.entity.enums.UserStatusEnum;
import io.mockx.service.exception.AdminErrorCodeEnum;
import io.mockx.service.exception.UserErrorCodeEnum;
import io.mockx.service.exception.WorkspaceErrorCodeEnum;
import io.mockx.service.repository.UserRepository;
import io.mockx.service.repository.WorkspaceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


/**
 * 管理端工作区治理（M2）：归属转移（PUT /admin-api/workspaces/{id}/transfer）。
 * 语义对齐 V22 迁移的 SQL 版（workspaces.user_id 重指）；区别于用户面转让
 * （WorkspaceService.transferOwnership：原所有者降 EDITOR、接收者摘成员行）——
 * 管理面只改归属，成员关系不动。
 */
@Service
public class AdminWorkspaceService {

    private final WorkspaceRepository workspaceRepository;
    private final UserRepository userRepository;
    private final AuditLogService auditLogService;

    public AdminWorkspaceService(WorkspaceRepository workspaceRepository,
                                 UserRepository userRepository,
                                 AuditLogService auditLogService) {
        this.workspaceRepository = workspaceRepository;
        this.userRepository = userRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public void transfer(Long workspaceId, Long targetUserId) {
        WorkspaceEntity workspace = Asserts.notNull(workspaceRepository.findById(workspaceId).orElse(null),
                WorkspaceErrorCodeEnum.WORKSPACE_NOT_FOUND);
        UserEntity target = Asserts.notNull(userRepository.findById(targetUserId).orElse(null),
                UserErrorCodeEnum.USER_NOT_FOUND);
        Asserts.isTrue(target.getStatus() == UserStatusEnum.ENABLED,
                AdminErrorCodeEnum.ADMIN_TRANSFER_TARGET_DISABLED);
        workspace.setUserId(target.getId());
        workspaceRepository.save(workspace);
        auditLogService.record(workspaceId, AuditActionEnum.ADMIN_TRANSFER_WORKSPACE,
                AuditResourceTypeEnum.WORKSPACE, workspaceId, workspace.getName());
    }
}
