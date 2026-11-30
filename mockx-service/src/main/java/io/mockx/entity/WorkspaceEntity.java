package io.mockx.entity;

import lombok.Data;
import lombok.EqualsAndHashCode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import org.hibernate.annotations.SoftDelete;
import jakarta.persistence.Table;

@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@SoftDelete(columnName = "deleted")
@Table(name = "workspaces")
public class WorkspaceEntity extends BaseEntity {


    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @Column(name = "user_id", nullable = false)
    private Long userId;
}
