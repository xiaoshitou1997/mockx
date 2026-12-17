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
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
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
 * 双链安全配置（2026-12-17 两表分离）：/admin-api/** 走管理员链（administrators 表令牌），
 * 其余走用户链（users 表令牌）；两类令牌带 principalType 声明并在对侧过滤器被拒绝，互不互通。
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final AdminJwtAuthenticationFilter adminJwtAuthenticationFilter;
    private final ApiKeyAuthenticationFilter apiKeyAuthenticationFilter;
    private final CsrfOriginGuardFilter csrfOriginGuardFilter;
    private final MessageSourceAccessor messageSourceAccessor;
    private final JsonMapper jsonMapper;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
                          AdminJwtAuthenticationFilter adminJwtAuthenticationFilter,
                          ApiKeyAuthenticationFilter apiKeyAuthenticationFilter,
                          CsrfOriginGuardFilter csrfOriginGuardFilter,
                          MessageSourceAccessor messageSourceAccessor,
                          JsonMapper jsonMapper) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.adminJwtAuthenticationFilter = adminJwtAuthenticationFilter;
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

    /** 管理端链：只匹配 /admin-api/**，认证主体来自 administrators 表。 */
    @Bean
    @Order(1)
    public SecurityFilterChain adminFilterChain(HttpSecurity http, CorsConfigurationSource corsConfigurationSource) throws Exception {
        http
                .securityMatcher("/admin-api/**")
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/admin-api/auth/login").permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/admin-api/**").permitAll()
                        .requestMatchers("/admin-api/**").authenticated())
                .exceptionHandling(eh -> eh
                        .authenticationEntryPoint((request, response, ex) ->
                                writeError(request, response, entryPointCode(request, AdminJwtAuthenticationFilter.SESSION_EXPIRED_ATTRIBUTE)))
                        .accessDeniedHandler((request, response, ex) ->
                                writeError(request, response, CommonErrorCodeEnum.COMMON_FORBIDDEN)))
                .addFilterBefore(csrfOriginGuardFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(adminJwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /** 用户端链：业务 /api/** 与静态资源，认证主体来自 users 表。 */
    @Bean
    @Order(2)
    public SecurityFilterChain filterChain(HttpSecurity http, CorsConfigurationSource corsConfigurationSource) throws Exception {
        http
                .securityMatcher("/api/**", "/", "/index.html", "/assets/**", "/favicon.ico", "/error")
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/login", "/api/health").permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/api/**").permitAll()
                        .requestMatchers("/", "/index.html", "/assets/**", "/favicon.ico", "/error").permitAll()
                        .requestMatchers("/api/**").authenticated()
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
