package io.mockx.entity;

import io.mockx.enums.WorkspaceMemberRole;
import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.Table;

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
