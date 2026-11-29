package io.mockx.security;

import io.jsonwebtoken.Claims;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Date;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.beans.factory.ObjectProvider;
/**
 * Logout token blacklist: blacklists by token fingerprint at logout; the auth filter checks the blacklist first.
 * Persists to Redis when available (survives restarts); degrades to an in-process Map otherwise.
 */
@Service
public class TokenBlacklistService {

    private static final Logger log = LoggerFactory.getLogger(TokenBlacklistService.class);
    private static final String KEY_PREFIX = "mockx:token-blacklist:";

    private final StringRedisTemplate redis;
    private final Map<String, Long> local = new ConcurrentHashMap<>();

    public TokenBlacklistService(ObjectProvider<StringRedisTemplate> redisProvider) {
        this.redis = redisProvider.getIfAvailable();
    }

    public void revoke(Claims claims, String rawToken) {
        String fingerprint = fingerprint(claims, rawToken);
        long ttlMillis = remainingMillis(claims);
        if (ttlMillis <= 0) {
            return; // Already-expired tokens need no blacklisting
        }
        if (redis != null) {
            try {
                redis.opsForValue().set(KEY_PREFIX + fingerprint, "1", Duration.ofMillis(ttlMillis));
                return;
            } catch (Exception e) {
                log.warn("Failed to write blacklist to Redis, falling back to in-process blacklist", e);
            }
        }
        local.put(fingerprint, System.currentTimeMillis() + ttlMillis);
    }

    public boolean isRevoked(Claims claims, String rawToken) {
        String fingerprint = fingerprint(claims, rawToken);
        if (redis != null) {
            try {
                if (Boolean.TRUE.equals(redis.hasKey(KEY_PREFIX + fingerprint))) {
                    return true;
                }
            } catch (Exception e) {
                // Falls back to local judgment when Redis is unavailable, but the failure must be logged (standards clauses 14/16: no silent degradation)
                log.warn("Token blacklist Redis check failed, fallback to local: {}", e.getMessage());
            }
        }
        Long until = local.get(fingerprint);
        if (until == null) {
            return false;
        }
        if (until < System.currentTimeMillis()) {
            local.remove(fingerprint);
            return false;
        }
        return true;
    }

    private String fingerprint(Claims claims, String rawToken) {
        String jti = claims.getId();
        String base = jti != null && !jti.isEmpty() ? jti : sha256(rawToken);
        return claims.getSubject() + ":" + base;
    }

    private long remainingMillis(Claims claims) {
        Date expiration = claims.getExpiration();
        if (expiration == null) {
            return 0;
        }
        return expiration.getTime() - System.currentTimeMillis();
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            // Falls back to the raw token when the digest algorithm is unavailable (still unique)
            return value;
        }
    }
}
