package io.mockx.security;

import java.util.Date;
import io.jsonwebtoken.Claims;
import io.mockx.config.JwtProperties;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    private final JwtProperties properties = properties();

    @Test
    void generateProducesVerifiableToken() {
        JwtService svc = new JwtService(properties);
        String token = svc.generate(7L, "alice", "ADMIN");
        Claims claims = svc.parse(token);
        assertEquals("7", claims.getSubject());
        assertEquals("alice", claims.get("username", String.class));
        assertEquals("ADMIN", claims.get("role", String.class));
        assertTrue(claims.getExpiration().after(new Date()));
    }

    @Test
    void expireMinutesDrivesExpiration() throws Exception {
        JwtService svc = new JwtService(properties);
        long start = System.currentTimeMillis();
        String token = svc.generate(1L, "bob", "USER");
        Claims claims = svc.parse(token);
        // expireMinutes=60 => ~3600s
        long diff = claims.getExpiration().getTime() - start;
        assertTrue(diff >= 3_500_000 && diff <= 3_700_000, "expiry=" + diff);
    }

    private static JwtProperties properties() {
        JwtProperties props = new JwtProperties();
        props.setSecret("mockx-test-secret-long-enough-for-hmac-256-key-0123456789abcdef");
        props.setExpireMinutes(60);
        return props;
    }
}