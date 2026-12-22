package io.mockx.service.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.mockx.service.repository.AuditLogRepository;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 写操作审计过滤器的注册位（2026-12-22 审计改造）：order=50 使其排在 Spring Security
 * 链（默认 order=-100）之后——SecurityContext 已从会话恢复，actor 可取；又在业务 Servlet
 * 之前，响应体可缓存提取资源 id/name。过滤器本体不加 @Component，避免 Boot 自动注册导致双重执行。
 */
@Configuration
public class WebAuditConfig {

    @Bean
    public FilterRegistrationBean<AuditWriteFilter> auditWriteFilterRegistration(
            AuditLogRepository auditLogRepository, ObjectMapper objectMapper) {
        FilterRegistrationBean<AuditWriteFilter> registration =
                new FilterRegistrationBean<>(new AuditWriteFilter(auditLogRepository, objectMapper));
        registration.setOrder(50);
        return registration;
    }
}
