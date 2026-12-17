package io.mockx.service.entity;

import io.mockx.service.entity.enums.AdminRoleEnum;
import io.mockx.service.entity.enums.UserStatusEnum;
import lombok.Getter;
import lombok.Setter;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;


/**
 * 平台管理员账号（administrators 表）：与业务用户（users 表）完全分离的两表模型。
 * 管理员不出现在任何 workspace 成员表；业务角色 RBAC 不作用于本表。
 */
@Getter
@Setter
@Entity
@Table(name = "administrators")
public class AdminAccountEntity extends BaseEntity {

    @Column(name = "username", nullable = false, unique = true, length = 64)
    private String username;

    @Column(name = "password", nullable = false, length = 64)
    private String password;

    @Column(name = "name", length = 64)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 16)
    private AdminRoleEnum role;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private UserStatusEnum status;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;
}
