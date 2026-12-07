package io.mockx.service.security;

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


@Service
public class TokenBlacklistService {

    private static final Logger log = LoggerFactory.getLogger(TokenBlacklistService.class);
    private static final String KEY_PREFIX = "mockx:token-blacklist:";

    private final StringRedisTemplate redis;
    private final Map<String, Long> local = new ConcurrentHashMap<>();
    private final java.util.concurrent.atomic.AtomicBoolean redisEverReachable = new java.util.concurrent.atomic.AtomicBoolean(false);

    public TokenBlacklistService(ObjectProvider<StringRedisTemplate> redisProvider) {
        this.redis = redisProvider.getIfAvailable();
    }

    public void revoke(Claims claims, String rawToken) {
        String fingerprint = fingerprint(claims, rawToken);
        long ttlMillis = remainingMillis(claims);
        if (ttlMillis <= 0) {
            return;
        }
        if (redis != null) {
            try {
                redis.opsForValue().set(KEY_PREFIX + fingerprint, "1", Duration.ofMillis(ttlMillis));
                redisEverReachable.set(true);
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
                boolean revoked = Boolean.TRUE.equals(redis.hasKey(KEY_PREFIX + fingerprint));
                redisEverReachable.set(true);
                if (revoked) {
                    return true;
                }
            } catch (Exception e) {
                if (redisEverReachable.get()) {
                    return failClosedAfterRedisOutage(fingerprint, e);
                }
                log.warn("Token blacklist Redis unreachable since startup, using in-process blacklist: {}", e.getMessage());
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

    private boolean failClosedAfterRedisOutage(String fingerprint, Exception e) {
        log.warn("Token blacklist Redis check failed after prior connectivity, failing closed: {}", e.getMessage());
        Long until = local.get(fingerprint);
        return until == null || until >= System.currentTimeMillis();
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
            return value;
        }
    }
}
