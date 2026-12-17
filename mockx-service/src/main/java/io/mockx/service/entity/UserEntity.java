package io.mockx.service.entity;

import io.mockx.service.entity.enums.UserStatusEnum;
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
@Table(name = "users")
public class UserEntity extends BaseEntity {

    @Column(name = "username", nullable = false, unique = true, length = 64)
    private String username;

    @Column(name = "password", nullable = false, length = 64)
    private String password;

    @Column(name = "name", length = 64)
    private String name;

    @Column(name = "role", nullable = false, length = 64)
    private String role;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private UserStatusEnum status;

    @Column(name = "quota_server")
    private Long quotaServer;

    @Column(name = "quota_endpoint")
    private Long quotaEndpoint;

    @Column(name = "quota_rps")
    private Long quotaRps;
}
