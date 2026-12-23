package io.mockx.service.entity;

import lombok.Getter;
import lombok.Setter;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;


/**
 * 系统设置（平台设计 D2 裁决）：运行时可变配置的单一事实源——DB 行为准，无行回落
 * mockx.app.* 初始缺省（yml/env）。键空间用点分域前缀（如 registration.enabled）。
 */
@Getter
@Setter
@Entity
@Table(name = "system_settings")
public class SystemSettingEntity extends TrackedBaseEntity {

    @Column(name = "key", nullable = false, unique = true, length = 64)
    private String key;

    @Column(name = "value", nullable = false, length = 32)
    private String value;

    @Column(name = "updated_by")
    private Long updatedBy;
}
