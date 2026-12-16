package io.mockx.service.entity;

import io.mockx.service.entity.enums.PermissionNodeTypeEnum;
import lombok.Getter;
import lombok.Setter;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import io.mockx.service.entity.BaseEntity;


@Getter
@Setter
@Entity
@Table(name = "permissions")
public class PermissionEntity extends BaseEntity {

    @Column(name = "code", nullable = false, unique = true, length = 64)
    private String code;

    @Column(name = "parent_code", length = 64)
    private String parentCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "node_type", nullable = false, length = 16)
    private PermissionNodeTypeEnum nodeType;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "route_path", length = 128)
    private String routePath;

    @Column(name = "label_key", length = 128)
    private String labelKey;

    @Column(name = "icon_key", length = 64)
    private String iconKey;
}
