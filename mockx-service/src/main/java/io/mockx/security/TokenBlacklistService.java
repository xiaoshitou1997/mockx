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

/**
 * 登出 token 黑名单：logout 时按 token 指纹拉黑，鉴权过滤器先查黑名单。
 * Redis 可用时持久化（重启不失效），不可用时退化为进程内 Map。
 */
@Service
public class TokenBlacklistService {

    private static final Logger log = LoggerFactory.getLogger(TokenBlacklistService.class);
    private static final String KEY_PREFIX = "mockx:token-blacklist:";

    private final org.springframework.data.redis.core.StringRedisTemplate redis;
    private final Map<String, Long> local = new ConcurrentHashMap<>();

    public TokenBlacklistService(org.springframework.beans.factory.ObjectProvider<org.springframework.data.redis.core.StringRedisTemplate> redisProvider) {
        this.redis = redisProvider.getIfAvailable();
    }

    /** 测试便捷构造：无 Redis，仅进程内黑名单。 */
    public TokenBlacklistService() {
        this.redis = null;
    }

    public void revoke(Claims claims, String rawToken) {
        String fingerprint = fingerprint(claims, rawToken);
        long ttlMillis = remainingMillis(claims);
        if (ttlMillis <= 0) {
            return; // 已过期的 token 无需拉黑
        }
        if (redis != null) {
            try {
                redis.opsForValue().set(KEY_PREFIX + fingerprint, "1", Duration.ofMillis(ttlMillis));
                return;
            } catch (Exception e) {
                log.warn("写入 Redis 黑名单失败，退化为进程内黑名单", e);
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
                // Redis 不可用时退化为本地判断，但必须记录失败（规范条款14/16：不静默降级）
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
            // 摘要算法不可用时退化为原始 token（仍然唯一）
            return value;
        }
    }
}
