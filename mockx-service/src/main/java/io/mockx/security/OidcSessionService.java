package io.mockx.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * OIDC 登录会话支撑：
 * 1. 一次性登录码——授权码流程成功后签发 256bit 随机码（Redis 60s 单次有效），前端持码换会话
 *    Cookie，JWT 不再经 URL 回传（浏览器历史/代理日志泄露面归零）；
 * 2. id_token 存档——按用户保存最近一次 OIDC 登录的 id_token（TTL 对齐会话有效期），
 *    登出时构造 IdP end_session 联邦登出地址。
 * Redis 可用时持久化，不可用时退化为进程内 Map（与 TokenBlacklistService 同策略）。
 */
@Service
public class OidcSessionService {

    private static final Logger log = LoggerFactory.getLogger(OidcSessionService.class);
    private static final String CODE_KEY_PREFIX = "mockx:oidc-login-code:";
    private static final String ID_TOKEN_KEY_PREFIX = "mockx:oidc-id-token:";
    private static final Duration CODE_TTL = Duration.ofSeconds(60);
    private static final int CODE_BYTES = 32;

    private final StringRedisTemplate redis;
    private final ClientRegistrationRepository clientRegistrationRepository;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, LoginCode> localCodes = new ConcurrentHashMap<>();
    private final Map<String, ExpiringValue> localIdTokens = new ConcurrentHashMap<>();

    public OidcSessionService(ObjectProvider<StringRedisTemplate> redisProvider,
                              ClientRegistrationRepository clientRegistrationRepository) {
        this.redis = redisProvider.getIfAvailable();
        this.clientRegistrationRepository = clientRegistrationRepository;
    }

    /** 测试便捷构造：无 Redis、无 IdP 元数据。 */
    public OidcSessionService() {
        this.redis = null;
        this.clientRegistrationRepository = null;
    }

    /** 签发一次性登录码，value 为待交换的 JWT；60s 单次有效。 */
    public String issueLoginCode(String jwt) {
        byte[] bytes = new byte[CODE_BYTES];
        random.nextBytes(bytes);
        String code = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        if (redis != null) {
            try {
                redis.opsForValue().set(CODE_KEY_PREFIX + code, jwt, CODE_TTL);
                return code;
            } catch (Exception e) {
                log.warn("写入 Redis OIDC 一次性码失败，退化为进程内存放", e);
            }
        }
        localCodes.put(code, new LoginCode(jwt, System.currentTimeMillis() + CODE_TTL.toMillis()));
        return code;
    }

    /** 原子消费一次性码；无效/过期/已用返回 null。 */
    public String consumeLoginCode(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        if (redis != null) {
            try {
                return redis.opsForValue().getAndDelete(CODE_KEY_PREFIX + code);
            } catch (Exception e) {
                log.warn("读取 Redis OIDC 一次性码失败，退化为进程内校验", e);
            }
        }
        LoginCode entry = localCodes.remove(code);
        if (entry == null || entry.expiresAt() < System.currentTimeMillis()) {
            return null;
        }
        return entry.jwt();
    }

    /** 存档 id_token 供联邦登出使用，TTL 对齐会话有效期。 */
    public void storeIdToken(Long userId, String idToken, Duration ttl) {
        if (idToken == null || idToken.isBlank()) {
            return;
        }
        if (redis != null) {
            try {
                redis.opsForValue().set(ID_TOKEN_KEY_PREFIX + userId, idToken, ttl);
                return;
            } catch (Exception e) {
                log.warn("写入 Redis id_token 存档失败，退化为进程内存放", e);
            }
        }
        localIdTokens.put(String.valueOf(userId), new ExpiringValue(idToken, System.currentTimeMillis() + ttl.toMillis()));
    }

    public String getIdToken(Long userId) {
        if (redis != null) {
            try {
                return redis.opsForValue().get(ID_TOKEN_KEY_PREFIX + userId);
            } catch (Exception e) {
                log.warn("读取 Redis id_token 存档失败，退化为进程内校验", e);
            }
        }
        ExpiringValue value = localIdTokens.get(String.valueOf(userId));
        if (value == null || value.expiresAt() < System.currentTimeMillis()) {
            if (value != null) {
                localIdTokens.remove(String.valueOf(userId));
            }
            return null;
        }
        return value.value();
    }

    public void clearIdToken(Long userId) {
        if (redis != null) {
            try {
                redis.delete(ID_TOKEN_KEY_PREFIX + userId);
            } catch (Exception e) {
                log.warn("删除 Redis id_token 存档失败", e);
            }
        }
        localIdTokens.remove(String.valueOf(userId));
    }

    /**
     * 构造 IdP 联邦登出地址（end_session_endpoint + id_token_hint + 回跳地址）。
     * IdP 元数据缺失或该用户无 id_token 存档时返回 null（仅本地登出）。
     */
    public String buildEndSessionUrl(Long userId, String appBaseUrl) {
        String idToken = getIdToken(userId);
        if (idToken == null || clientRegistrationRepository == null) {
            return null;
        }
        // 单 IdP 接入（application.yml: logto）；多 IdP 时按主体来源路由
        ClientRegistration registration = clientRegistrationRepository.findByRegistrationId("logto");
        if (registration == null) {
            return null;
        }
        Object endpoint = registration.getProviderDetails().getConfigurationMetadata().get("end_session_endpoint");
        if (!(endpoint instanceof String uri) || uri.isBlank()) {
            return null;
        }
        return uri
                + "?id_token_hint=" + java.net.URLEncoder.encode(idToken, java.nio.charset.StandardCharsets.UTF_8)
                + "&post_logout_redirect_uri=" + java.net.URLEncoder.encode(appBaseUrl, java.nio.charset.StandardCharsets.UTF_8);
    }

    private record LoginCode(String jwt, long expiresAt) {
    }

    private record ExpiringValue(String value, long expiresAt) {
    }
}
