package io.mockx.entity;

import lombok.Data;
import lombok.EqualsAndHashCode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "api_keys")
public class ApiKeyEntity extends BaseEntity {

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "key_hash", nullable = false, unique = true, length = 128)
    private String keyHash;

    /** 明文前缀（如 mk_Ab12），仅用于列表辨认，不含完整密钥 */
    @Column(name = "key_prefix", length = 16)
    private String keyPrefix;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private Boolean active = true;
}
