package io.mockx.dto.audit;

import io.mockx.enums.AuditAction;
import io.mockx.enums.AuditResourceType;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class AuditLogView {
    private Long id;
    private Long workspaceId;
    private Long actorId;
    private String actorName;
    private AuditAction action;
    private AuditResourceType resourceType;
    private Long resourceId;
    private String resourceName;
    private LocalDateTime createdAt;
}
