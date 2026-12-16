package io.mockx.service.entity;

import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.enums.ServerEnvironmentEnum;
import io.mockx.service.entity.enums.ServerStatusEnum;
import io.mockx.service.entity.StringListConverter;
import lombok.Getter;
import lombok.Setter;

import org.hibernate.annotations.JdbcType;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.descriptor.jdbc.VarcharJdbcType;
import java.sql.Types;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Version;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import io.mockx.service.entity.BaseEntity;


@Getter
@Setter
@Entity
@Table(name = "servers")
public class ServerEntity extends BaseEntity {

    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @Column(name = "description", length = 2000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "environment", length = 16)
    private ServerEnvironmentEnum environment;

    @Column(name = "tags", length = 4096)
    @JdbcType(VarcharJdbcType.class)
    @Convert(converter = StringListConverter.class)
    private List<String> tags = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(name = "protocol", nullable = false, length = 16)
    private ProtocolEnum protocol;

    @Column(name = "host", length = 255)
    private String host;

    @Column(name = "port", nullable = false)
    private Integer port;

    @Column(name = "tls_enabled")
    private Boolean tlsEnabled;

    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "cert_pem")
    private String certPem;

    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "key_pem")
    private String keyPem;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private ServerStatusEnum status;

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
    @Version
    @Column(name = "version")
    private Long version;
}
