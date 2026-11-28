package io.mockx.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;

import java.util.Locale;

/**
 * 生产环境护栏：拒绝「Hibernate 自动改 schema」的启动配置。
 *
 * <p>规范要求 schema 的真相源是版本化迁移脚本（java-guide「数据库与事务」：
 * 生产禁止自动重建；{@code create-drop}/{@code update} 仅限开发与测试）。
 * {@code application-prod.yml} 已把默认值设为 {@code validate}，但环境变量
 * （{@code MOCKX_DDL_AUTO} / {@code SPRING_JPA_HIBERNATE_DDL_AUTO}）可以覆盖，
 * 误配会在生产静默改库。本类在启动完成后立即检查并终止进程，把这个错误挡在业务流量之前。</p>
 *
 * <p>这里用 {@code ApplicationReadyEvent} 而非构造期校验：配置绑定已完成、失败信息可读，
 * 且此时尚未接收请求。抛异常会让 Spring Boot 以非零码退出并打印明确原因。</p>
 */
@Configuration
@Profile("prod")
public class ProductionSchemaGuard {

    private static final Logger log = LoggerFactory.getLogger(ProductionSchemaGuard.class);

    private final String ddlAuto;

    public ProductionSchemaGuard(
            @Value("${spring.jpa.hibernate.ddl-auto:validate}") String ddlAuto) {
        this.ddlAuto = ddlAuto == null ? "validate" : ddlAuto.trim().toLowerCase(Locale.ROOT);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void verifySchemaPolicy() {
        if (!"validate".equals(ddlAuto)) {
            String message = "生产环境禁止 Hibernate 自动改 schema：spring.jpa.hibernate.ddl-auto=" + ddlAuto
                    + "（允许值仅 validate）。schema 变更请走 Flyway 迁移脚本。";
            log.error(message);
            throw new IllegalStateException(message);
        }
        log.info("生产 schema 策略校验通过：ddl-auto=validate（schema 真相源为 Flyway 迁移脚本）");
    }
}
