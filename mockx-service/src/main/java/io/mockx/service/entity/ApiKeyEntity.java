package io.mockx.service.entity;

import lombok.Getter;
import lombok.Setter;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import io.mockx.service.entity.BaseEntity;

@Getter
@Setter
@Entity
@Table(name = "api_keys")
public class ApiKeyEntity extends BaseEntity {

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "key_hash", nullable = false, unique = true, length = 128)
    private String keyHash;

    @Column(name = "key_prefix", length = 16)
    private String keyPrefix;

    @Column(name = "name", nullable = false, length = 64)
    private String name;

    @Column(name = "active", nullable = false)
    private Boolean active = true;
}
