package io.mockx.config;

import io.mockx.security.UserPrincipal;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

/**
 * JPA 审计装配：{@code @CreatedBy}/{@code @LastModifiedBy} 由当前认证上下文自动填充
 * （spring-guide「JPA 数据访问」：操作人经 {@code AuditorAware} 从认证上下文解析，
 * 不在业务代码逐实体手写填充）。
 *
 * <p>无认证主体（启动期播种、迁移任务、异步线程）时返回空，字段保持 null，
 * 不伪造操作人。</p>
 */
@Configuration
@EnableJpaAuditing(auditorAwareRef = "auditorAware")
public class JpaAuditingConfig {

    @Bean
    public AuditorAware<Long> auditorAware() {
        return () -> {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication == null || !(authentication.getPrincipal() instanceof UserPrincipal principal)) {
                return Optional.empty();
            }
            return Optional.ofNullable(principal.getUserId());
        };
    }
}
