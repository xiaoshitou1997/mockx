package io.mockx.config;

import org.hibernate.boot.model.TypeContributions;
import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.service.ServiceRegistry;
import org.hibernate.type.descriptor.java.JavaType;
import org.hibernate.type.descriptor.jdbc.JdbcType;
import org.hibernate.type.descriptor.sql.DdlType;
import org.hibernate.type.descriptor.sql.spi.DdlTypeRegistry;

import java.sql.Types;

/**
 * PostgreSQL 方言定制：LONGVARCHAR（@JdbcTypeCode(LONGVARCHAR) 的大文本列）渲染为原生 text，
 * 而非基类默认的 varchar(32600)——文本列（场景载荷/请求日志/LLM 输出）无长度上限，
 * 与 Flyway V1 基线（text 列）保持一致，validate 模式下两侧口径统一。
 * H2 测试侧不受影响（H2Dialect 将 LONGVARCHAR 映射为 CLOB，测试模式原生支持）。
 */
public class MockxPostgreSQLDialect extends PostgreSQLDialect {

    @Override
    public void registerColumnTypes(TypeContributions typeContributions, ServiceRegistry serviceRegistry) {
        super.registerColumnTypes(typeContributions, serviceRegistry);
        DdlTypeRegistry registry = typeContributions.getTypeConfiguration().getDdlTypeRegistry();
        DdlType varcharDdlType = registry.getDescriptor(Types.VARCHAR);
        registry.addDescriptor(Types.LONGVARCHAR, new DdlType() {
            @Override
            public int getSqlTypeCode() {
                return Types.LONGVARCHAR;
            }

            @Override
            public String getRawTypeName() {
                return "text";
            }

            @Override
            public String getTypeName(Long length, Integer precision, Integer scale) {
                return "text";
            }

            @Override
            public String getCastTypeName(JdbcType jdbcType, JavaType<?> javaType) {
                return varcharDdlType.getCastTypeName(jdbcType, javaType);
            }

            @Override
            public String getCastTypeName(JdbcType jdbcType, JavaType<?> javaType,
                                          Long length, Integer precision, Integer scale) {
                return varcharDdlType.getCastTypeName(jdbcType, javaType, length, precision, scale);
            }
        });
    }
}
