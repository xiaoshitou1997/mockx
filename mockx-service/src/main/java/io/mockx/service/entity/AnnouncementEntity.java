package io.mockx.service.entity;

import lombok.Getter;
import lombok.Setter;

import org.hibernate.annotations.JdbcTypeCode;
import java.sql.Types;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import io.mockx.service.entity.BaseEntity;


/**
 * 平台公告（M2 管理台）：管理员维护，用户面仅拉取 enabled=true 的最新列表。
 */
@Getter
@Setter
@Entity
@Table(name = "announcements")
public class AnnouncementEntity extends BaseEntity {

    @Column(name = "title", nullable = false, length = 128)
    private String title;

    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "content", nullable = false)
    private String content;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;
}
