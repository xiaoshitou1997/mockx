package io.mockx.entity;

import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Table;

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
