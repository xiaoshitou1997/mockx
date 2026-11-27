package io.mockx.entity;

import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.annotations.Type;

import org.hibernate.annotations.JdbcTypeCode;
import java.sql.Types;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import io.mockx.enums.Protocol;
import io.mockx.enums.TemplateScope;

@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "templates")
public class TemplateEntity extends BaseEntity {

    @Column(nullable = false)
    private String name;

    // 描述参与关键字搜索（LOWER(COALESCE(description,''))）：PostgreSQL 下 @Lob 会映射为 oid。
    // TextType 走 LONGVARCHAR：MySQL=longtext、PostgreSQL=text、H2 兼容。
    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column
    private String description;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private Protocol protocol;

    @Column
    private String category;

    @Column
    private String version;

    @Column
    private String host;

    @Column
    private Integer port;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private TemplateScope scope = TemplateScope.SYSTEM;

    @Column(name = "workspace_id")
    private Long workspaceId;

    @Column(name = "user_id")
    private Long userId;

    @Column(nullable = false, length = 16)
    private String source = "BUILTIN";

    // TextType 而非 @Lob：PostgreSQL 下 @Lob 映射为 oid，读取必须在事务内
    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "panels_json")
    private String panelsJson;
}
