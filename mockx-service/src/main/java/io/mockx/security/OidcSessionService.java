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
 * OIDC login session support:
 * 1. One-time login code — after the authorization code flow succeeds, issues a 256-bit random code (Redis, 60s,
 *    single use); the frontend exchanges the code for a session cookie, and the JWT is no longer passed through
 *    the URL (eliminating the browser-history/proxy-log leak surface);
 * 2. id_token archive — saves the id_token of the most recent OIDC login per user (TTL aligned with session
 *    lifetime), used at logout to build the IdP end_session federated logout URL.
 * Persists to Redis when available; degrades to an in-process Map otherwise (same strategy as TokenBlacklistService).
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

    /** Issues a one-time login code whose value is the JWT to be exchanged; valid for 60s, single use. */
    public String issueLoginCode(String jwt) {
        byte[] bytes = new byte[CODE_BYTES];
        random.nextBytes(bytes);
        String code = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        if (redis != null) {
            try {
                redis.opsForValue().set(CODE_KEY_PREFIX + code, jwt, CODE_TTL);
                return code;
            } catch (Exception e) {
                log.warn("Failed to write OIDC one-time code to Redis, falling back to in-process storage", e);
            }
        }
        localCodes.put(code, new LoginCode(jwt, System.currentTimeMillis() + CODE_TTL.toMillis()));
        return code;
    }

    /** Atomically consumes the one-time code; returns null if invalid, expired, or already used. */
    public String consumeLoginCode(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        if (redis != null) {
            try {
                return redis.opsForValue().getAndDelete(CODE_KEY_PREFIX + code);
            } catch (Exception e) {
                log.warn("Failed to read OIDC one-time code from Redis, falling back to in-process verification", e);
            }
        }
        LoginCode entry = localCodes.remove(code);
        if (entry == null || entry.expiresAt() < System.currentTimeMillis()) {
            return null;
        }
        return entry.jwt();
    }

    /** Archives the id_token for federated logout; TTL aligned with session lifetime. */
    public void storeIdToken(Long userId, String idToken, Duration ttl) {
        if (idToken == null || idToken.isBlank()) {
            return;
        }
        if (redis != null) {
            try {
                redis.opsForValue().set(ID_TOKEN_KEY_PREFIX + userId, idToken, ttl);
                return;
            } catch (Exception e) {
                log.warn("Failed to write id_token archive to Redis, falling back to in-process storage", e);
            }
        }
        localIdTokens.put(String.valueOf(userId), new ExpiringValue(idToken, System.currentTimeMillis() + ttl.toMillis()));
    }

    public String getIdToken(Long userId) {
        if (redis != null) {
            try {
                return redis.opsForValue().get(ID_TOKEN_KEY_PREFIX + userId);
            } catch (Exception e) {
                log.warn("Failed to read id_token archive from Redis, falling back to in-process verification", e);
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
                log.warn("Failed to delete id_token archive from Redis", e);
            }
        }
        localIdTokens.remove(String.valueOf(userId));
    }

    /**
     * Builds the IdP federated logout URL (end_session_endpoint + id_token_hint + post-logout redirect).
     * Returns null when IdP metadata is missing or the user has no archived id_token (local logout only).
     */
    public String buildEndSessionUrl(Long userId, String appBaseUrl) {
        String idToken = getIdToken(userId);
        if (idToken == null || clientRegistrationRepository == null) {
            return null;
        }
        // Single IdP integration (application.yml: logto); with multiple IdPs, route by principal origin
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
