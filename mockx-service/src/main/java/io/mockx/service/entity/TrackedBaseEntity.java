package io.mockx.service.entity;

import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.LastModifiedBy;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;

/**
 * 创改人扩展基类（V35 结构终稿波）：仅 users 与 system_settings 保留
 * （开户人/配置改动人），其余表的证据链交给 audit_logs。
 */
@Getter
@Setter
@MappedSuperclass
public class TrackedBaseEntity extends BaseEntity {

    @CreatedBy
    @Column(name = "created_by")
    private Long createdBy;

    @LastModifiedBy
    @Column(name = "updated_by")
    private Long updatedBy;
}
