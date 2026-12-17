package io.mockx.service.service.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.mockx.service.config.JwtProperties;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;


@Component
public class JwtService {

    private final SecretKey key;
    private final long expireMillis;

    public JwtService(JwtProperties properties) {
        String secret = properties.getSecret();
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("MOCKX_JWT_SECRET not configured: the JWT signing secret must be injected via environment variable, refusing to start");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expireMillis = properties.getExpireMinutes() * 60_000L;
    }

    public String generate(Long userId, String username, String role) {
        return build(userId, username, role, "USER");
    }

    /** 管理端令牌：principalType=ADMIN，用户端过滤器对它一律不认证。 */
    public String generateAdmin(Long userId, String username, String role) {
        return build(userId, username, role, "ADMIN");
    }

    private String build(Long userId, String username, String role, String principalType) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("username", username)
                .claim("role", role)
                .claim("principalType", principalType)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusMillis(expireMillis)))
                .signWith(key)
                .compact();
    }

    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
