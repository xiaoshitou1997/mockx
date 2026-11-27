package io.mockx.entity;

import io.mockx.enums.WorkspaceMemberRole;
import lombok.Data;
import lombok.EqualsAndHashCode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "workspace_members")
public class WorkspaceMemberEntity extends BaseEntity {
    @Column(name = "workspace_id", nullable = false)
    private Long workspaceId;
    @Column(name = "user_id", nullable = false)
    private Long userId;
    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private WorkspaceMemberRole role;
}
