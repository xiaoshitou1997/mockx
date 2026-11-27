package io.mockx.entity;

import io.mockx.enums.Protocol;
import io.mockx.enums.ServerEnvironment;
import io.mockx.enums.ServerStatus;
import io.mockx.persistence.StringListConverter;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.hibernate.annotations.Type;

import org.hibernate.annotations.JdbcTypeCode;
import java.sql.Types;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "servers")
public class ServerEntity extends BaseEntity {

    @Column(nullable = false)
    private String name;
    @Column(length = 2000)
    private String description;
    @Enumerated(EnumType.STRING)
    private ServerEnvironment environment;
    // 标签需参与 lower()/like 过滤：不能用 @Lob（PostgreSQL 下映射为 oid，lower(oid) 不存在）；
    // TextType 又不能与 AttributeConverter 同时使用（Hibernate 注解约束），故按定长字符串存储。
    // @JdbcType 强钉 VARCHAR：Hibernate 7 对 Collection 域 AttributeConverter 推断为 bytea 绑定
    // （lower(bytea) 无此函数），@JdbcTypeCode 会被 converter 推断覆盖，须用注解引用具体 JdbcType
    @Column(length = 4096)
    @org.hibernate.annotations.JdbcType(org.hibernate.type.descriptor.jdbc.VarcharJdbcType.class)
    @Convert(converter = StringListConverter.class)
    private List<String> tags = new ArrayList<>();
    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private Protocol protocol;
    private String host;
    @Column(nullable = false)
    private Integer port;
    @Column(name = "tls_enabled")
    private Boolean tlsEnabled;
    // TextType 而非 @Lob：PostgreSQL 下 @Lob 映射为 oid，读取必须在事务内
    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "cert_pem")
    private String certPem;
    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "key_pem")
    private String keyPem;
    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private ServerStatus status;
    @Column(name = "restart_required", nullable = false)
    private Boolean restartRequired = false;
    @Column(name = "user_id", nullable = false)
    private Long userId;
    @Column(name = "workspace_id", nullable = false)
    private Long workspaceId;
    @Column(name = "source_template_id")
    private Long sourceTemplateId;
    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "panels_json")
    private String panelsJson;
}
