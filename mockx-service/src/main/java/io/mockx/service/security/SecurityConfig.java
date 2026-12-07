package io.mockx.service.security;

import java.io.IOException;

import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.common.error.ErrorCode;
import io.mockx.common.web.RestAuthenticationEntryPoint;
import io.mockx.service.config.CorsProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.i18n.LocaleContextHolder;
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
import io.mockx.service.security.ApiKeyAuthenticationFilter;
import io.mockx.service.security.CsrfOriginGuardFilter;
import io.mockx.service.security.JwtAuthenticationFilter;
import io.mockx.service.security.OidcLoginSuccessHandler;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final OidcLoginSuccessHandler oidcLoginSuccessHandler;
    private final ApiKeyAuthenticationFilter apiKeyAuthenticationFilter;
    private final CsrfOriginGuardFilter csrfOriginGuardFilter;
    private final MessageSourceAccessor messageSourceAccessor;
    private final JsonMapper jsonMapper;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
                          ApiKeyAuthenticationFilter apiKeyAuthenticationFilter,
                          CsrfOriginGuardFilter csrfOriginGuardFilter,
                          OidcLoginSuccessHandler oidcLoginSuccessHandler,
                          MessageSourceAccessor messageSourceAccessor,
                          JsonMapper jsonMapper) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.apiKeyAuthenticationFilter = apiKeyAuthenticationFilter;
        this.csrfOriginGuardFilter = csrfOriginGuardFilter;
        this.oidcLoginSuccessHandler = oidcLoginSuccessHandler;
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
        return source;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, CorsConfigurationSource corsConfigurationSource) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/login", "/api/auth/oidc/exchange", "/api/health").permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/api/**").permitAll()
                        .requestMatchers("/oauth2/**", "/login/oauth2/code/**").permitAll()
                        .requestMatchers("/", "/index.html", "/assets/**", "/favicon.ico", "/error").permitAll()
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().permitAll())
                .exceptionHandling(eh -> eh
                        .authenticationEntryPoint((request, response, ex) ->
                                writeError(request, response, entryPointCode(request)))
                        .accessDeniedHandler((request, response, ex) ->
                                writeError(request, response, CommonErrorCodeEnum.COMMON_FORBIDDEN)))
                .oauth2Login(oauth -> oauth.successHandler(oidcLoginSuccessHandler))
                .addFilterBefore(csrfOriginGuardFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(apiKeyAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    private ErrorCode entryPointCode(HttpServletRequest request) {
        return Boolean.TRUE.equals(request.getAttribute(JwtAuthenticationFilter.SESSION_EXPIRED_ATTRIBUTE))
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
