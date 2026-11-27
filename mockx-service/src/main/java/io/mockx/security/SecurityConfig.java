package io.mockx.security;

import java.io.IOException;

import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.common.error.ErrorCode;
import io.mockx.common.web.ApiResponse;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.HttpServletResponse;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final OidcLoginSuccessHandler oidcLoginSuccessHandler;
    private final ApiKeyAuthenticationFilter apiKeyAuthenticationFilter;
    private final ObjectMapper objectMapper;
    private final MessageSource messageSource;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
                          ApiKeyAuthenticationFilter apiKeyAuthenticationFilter,
                          OidcLoginSuccessHandler oidcLoginSuccessHandler,
                          ObjectMapper objectMapper,
                          MessageSource messageSource) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.apiKeyAuthenticationFilter = apiKeyAuthenticationFilter;
        this.oidcLoginSuccessHandler = oidcLoginSuccessHandler;
        this.objectMapper = objectMapper;
        this.messageSource = messageSource;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                // CSRF 由 CsrfOriginGuardFilter 承担（Origin 同源校验 + SameSite=Lax 会话 Cookie 双层防线）：
                // API 为 Bearer/Cookie 双通道 JWT 无状态会话，非服务端 session，不用 Spring CSRF token 机制
                .csrf(csrf -> csrf.disable())
                .cors(cors -> {
                })
                // OIDC 授权码流程需要短暂会话存放 state；其余 API 仍无会话语义（JWT）
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/login", "/api/auth/oidc/exchange", "/api/health").permitAll()
                        .requestMatchers("/oauth2/**", "/login/oauth2/code/**").permitAll()
                        .requestMatchers("/", "/index.html", "/assets/**", "/favicon.ico", "/error").permitAll()
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().permitAll())
                .exceptionHandling(eh -> eh
                        .authenticationEntryPoint((request, response, ex) ->
                                writeError(response, entryPointCode(request)))
                        .accessDeniedHandler((request, response, ex) ->
                                writeError(response, CommonErrorCodeEnum.COMMON_FORBIDDEN)))
                .oauth2Login(oauth -> oauth.successHandler(oidcLoginSuccessHandler))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(apiKeyAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /** 未认证统一 COMMON_UNAUTHORIZED；凭据过期（认证过滤器标记）映射 COMMON_SESSION_EXPIRED 引导重新认证。 */
    private ErrorCode entryPointCode(jakarta.servlet.http.HttpServletRequest request) {
        return Boolean.TRUE.equals(request.getAttribute(JwtAuthenticationFilter.SESSION_EXPIRED_ATTRIBUTE))
                ? CommonErrorCodeEnum.COMMON_SESSION_EXPIRED
                : CommonErrorCodeEnum.COMMON_UNAUTHORIZED;
    }

    /** servlet 层直写响应：文案按请求 locale 渲染，包络与全局异常处理器同构，不带堆栈。 */
    private void writeError(HttpServletResponse response, ErrorCode code) throws IOException {
        response.setStatus(code.status().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        String message = messageSource.getMessage(code.messageKey(), null, code.code(), LocaleContextHolder.getLocale());
        response.getWriter().write(objectMapper.writeValueAsString(ApiResponse.error(code.code(), message)));
    }
}
