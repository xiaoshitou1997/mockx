package io.mockx.entity;

import io.mockx.enums.Protocol;
import io.mockx.enums.TemplateScope;
import io.mockx.enums.TemplateSource;
import lombok.Data;
import lombok.EqualsAndHashCode;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SoftDelete;
import java.sql.Types;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@SoftDelete(columnName = "deleted")
@Table(name = "templates")
public class TemplateEntity extends BaseEntity {


    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "description")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "protocol", nullable = false, length = 16)
    private Protocol protocol;

    @Column(name = "category", length = 50)
    private String category;

    @Column(name = "version", length = 20)
    private String version;

    @Column(name = "host", length = 255)
    private String host;

    @Column(name = "port")
    private Integer port;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope", nullable = false, length = 16)
    private TemplateScope scope = TemplateScope.SYSTEM;

    @Column(name = "workspace_id")
    private Long workspaceId;

    @Column(name = "user_id")
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 16)
    private TemplateSource source = TemplateSource.BUILTIN;

    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "panels_json")
    private String panelsJson;
}
