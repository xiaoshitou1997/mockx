package io.mockx.service.service.security;

import java.io.IOException;

import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.common.error.ErrorCode;
import io.mockx.common.web.RestAuthenticationEntryPoint;
import io.mockx.service.config.CorsProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.servlet.support.RequestContextUtils;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

import org.springframework.context.support.MessageSourceAccessor;

import tools.jackson.databind.json.JsonMapper;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 双链安全配置（R1' 合表改向）：单一令牌体系（users 表统一认证，JwtAuthenticationFilter）。
 * /admin-api/** 由框架级角色守卫 hasAnyAuthority(ROLE_SUPER/OPS/AUDITOR) 把关，
 * 业务 /api/** 登录即全功能（业务约束在 Service 层：工作区归属 + 配额）。
 */
@Configuration
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final ApiKeyAuthenticationFilter apiKeyAuthenticationFilter;
    private final CsrfOriginGuardFilter csrfOriginGuardFilter;
    private final MessageSourceAccessor messageSourceAccessor;
    private final JsonMapper jsonMapper;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
                          ApiKeyAuthenticationFilter apiKeyAuthenticationFilter,
                          CsrfOriginGuardFilter csrfOriginGuardFilter,
                          MessageSourceAccessor messageSourceAccessor,
                          JsonMapper jsonMapper) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.apiKeyAuthenticationFilter = apiKeyAuthenticationFilter;
        this.csrfOriginGuardFilter = csrfOriginGuardFilter;
        this.messageSourceAccessor = messageSourceAccessor;
        this.jsonMapper = jsonMapper;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(CorsProperties properties) {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        List<String> origins = properties.getAllowedOrigins();
        if (origins == null || origins.isEmpty()) {
            return source;
        }
        if (origins.contains("*")) {
            throw new IllegalStateException("MOCKX_CORS_ALLOWED_ORIGINS must not be *: list allowed origins explicitly");
        }
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(origins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);
        source.registerCorsConfiguration("/api/**", configuration);
        source.registerCorsConfiguration("/admin-api/**", configuration);
        return source;
    }

    /** 管理端链：只匹配 /admin-api/**，ROLE_SUPER/OPS/AUDITOR 帧守卫（AUDITOR 只读由控制器内 requireWriteRole 二道把关）。 */
    @Bean
    @Order(1)
    public SecurityFilterChain adminFilterChain(HttpSecurity http, CorsConfigurationSource corsConfigurationSource,
                                                JwtAuthenticationFilter jwtAuthenticationFilter) throws Exception {
        http
                .securityMatcher("/admin-api/**")
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/admin-api/**").permitAll()
                        .anyRequest().hasAnyAuthority("ROLE_SUPER", "ROLE_OPS", "ROLE_AUDITOR"))
                .exceptionHandling(eh -> eh
                        .authenticationEntryPoint((request, response, ex) ->
                                writeError(request, response, entryPointCode(request, JwtAuthenticationFilter.SESSION_EXPIRED_ATTRIBUTE)))
                        .accessDeniedHandler((request, response, ex) ->
                                writeError(request, response, CommonErrorCodeEnum.COMMON_FORBIDDEN)))
                .addFilterBefore(csrfOriginGuardFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /** 用户端链：业务 /api/** 与静态资源，认证主体来自 users 表。 */
    @Bean
    @Order(2)
    public SecurityFilterChain filterChain(HttpSecurity http, CorsConfigurationSource corsConfigurationSource) throws Exception {
        http
                // /mcp/** 收编进业务链：独立路径不落任何 securityMatcher 时=完全裸奔在 Spring Security 之外
                .securityMatcher("/api/**", "/mcp/**", "/", "/index.html", "/assets/**", "/favicon.ico", "/error")
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/login", "/api/auth/register", "/api/health").permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/api/**").permitAll()
                        .requestMatchers("/", "/index.html", "/assets/**", "/favicon.ico", "/error").permitAll()
                        .requestMatchers("/api/**", "/mcp/**").authenticated()
                        .anyRequest().permitAll())
                .exceptionHandling(eh -> eh
                        .authenticationEntryPoint((request, response, ex) ->
                                writeError(request, response, entryPointCode(request, JwtAuthenticationFilter.SESSION_EXPIRED_ATTRIBUTE)))
                        .accessDeniedHandler((request, response, ex) ->
                                writeError(request, response, CommonErrorCodeEnum.COMMON_FORBIDDEN)))
                .addFilterBefore(csrfOriginGuardFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(apiKeyAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    private ErrorCode entryPointCode(HttpServletRequest request, String expiredAttribute) {
        return Boolean.TRUE.equals(request.getAttribute(expiredAttribute))
                ? CommonErrorCodeEnum.COMMON_SESSION_EXPIRED
                : CommonErrorCodeEnum.COMMON_UNAUTHORIZED;
    }

    private void writeError(HttpServletRequest request,
                            HttpServletResponse response,
                            ErrorCode code) throws IOException {
        LocaleContextHolder.setLocale(RequestContextUtils.getLocale(request));
        try {
            RestAuthenticationEntryPoint.render(response, code, messageSourceAccessor, jsonMapper);
        } finally {
            LocaleContextHolder.resetLocaleContext();
        }
    }
}
