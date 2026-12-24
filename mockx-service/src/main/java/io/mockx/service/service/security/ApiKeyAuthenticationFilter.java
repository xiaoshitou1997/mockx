package io.mockx.service.service.security;

import org.springframework.util.StringUtils;
import java.nio.charset.StandardCharsets;
import io.mockx.service.entity.ApiKeyEntity;
import io.mockx.service.entity.enums.UserStatusEnum;
import io.mockx.service.repository.ApiKeyRepository;
import io.mockx.service.entity.UserEntity;
import io.mockx.service.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;

import io.mockx.service.service.security.UserPrincipal;

/**
 * API Key 认证过滤器（R1' 与 JwtAuthenticationFilter 同语义）：authorities = ROLE_<users.role>，
 * principal = UserPrincipal；权限点体系已退役，不再解析全局权限集。
 */
@Component
public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ApiKeyAuthenticationFilter.class);
    private static final String HEADER_NAME = "X-API-Key";

    private final ApiKeyRepository apiKeyRepository;
    private final UserRepository userRepository;
    private final io.mockx.service.service.ApiKeyUsageService apiKeyUsageService;

    public ApiKeyAuthenticationFilter(ApiKeyRepository apiKeyRepository, UserRepository userRepository,
                                      io.mockx.service.service.ApiKeyUsageService apiKeyUsageService) {
        this.apiKeyRepository = apiKeyRepository;
        this.userRepository = userRepository;
        this.apiKeyUsageService = apiKeyUsageService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String apiKey = request.getHeader(HEADER_NAME);
        if (StringUtils.hasText(apiKey) && SecurityContextHolder.getContext().getAuthentication() == null) {
            authenticate(apiKey);
        }
        filterChain.doFilter(request, response);
    }

    private void authenticate(String key) {
        try {
            ApiKeyEntity apiKey = apiKeyRepository.findByKeyHash(hashKey(key)).orElse(null);
            if (apiKey == null || !Boolean.TRUE.equals(apiKey.getActive())) {
                return;
            }
            UserEntity user = userRepository.findById(apiKey.getUserId()).orElse(null);
            if (user == null || user.getStatus() != UserStatusEnum.ENABLED) {
                return;
            }
            UserPrincipal principal = new UserPrincipal(user.getId(), user.getUsername(), user.getRole());
            UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                    principal, null,
                    List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole())));
            SecurityContextHolder.getContext().setAuthentication(auth);
            // 最近使用：异步+60s 节流，不阻塞鉴权链路（ApiKeyUsageService）
            apiKeyUsageService.touch(apiKey.getId());
        } catch (Exception e) {
            log.debug("API key authentication failed", e);
        }
    }

    private String hashKey(String key) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(key.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
