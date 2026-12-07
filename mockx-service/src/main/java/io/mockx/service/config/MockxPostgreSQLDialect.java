package io.mockx.service.config;

import org.hibernate.boot.model.TypeContributions;
import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.service.ServiceRegistry;
import org.hibernate.type.descriptor.java.JavaType;
import org.hibernate.type.descriptor.jdbc.JdbcType;
import org.hibernate.type.descriptor.sql.DdlType;
import org.hibernate.type.descriptor.sql.spi.DdlTypeRegistry;

import java.sql.Types;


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
