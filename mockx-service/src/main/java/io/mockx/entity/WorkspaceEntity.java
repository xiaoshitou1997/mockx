package io.mockx.entity;

import lombok.Data;
import lombok.EqualsAndHashCode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "workspaces")
public class WorkspaceEntity extends BaseEntity {
    @Column(nullable = false)
    private String name;
    @Column(name = "user_id", nullable = false)
    private Long userId;
}
