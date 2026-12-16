package io.mockx.service.service.security;

import java.util.Date;
import io.jsonwebtoken.Claims;
import io.mockx.service.config.JwtProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.service.security.JwtService;

class JwtServiceTest {

    private final JwtProperties properties = properties();

    @Test
    void generateProducesVerifiableToken() {
        JwtService svc = new JwtService(properties);
        String token = svc.generate(7L, "alice", "ADMIN");
        Claims claims = svc.parse(token);
        assertThat(claims.getSubject()).isEqualTo("7");
        assertThat(claims.get("username", String.class)).isEqualTo("alice");
        assertThat(claims.get("role", String.class)).isEqualTo("ADMIN");
        assertThat(claims.getExpiration().after(new Date())).isTrue();
    }

    @Test
    void expireMinutesDrivesExpiration() throws Exception {
        JwtService svc = new JwtService(properties);
        long start = System.currentTimeMillis();
        String token = svc.generate(1L, "bob", "USER");
        Claims claims = svc.parse(token);
        long diff = claims.getExpiration().getTime() - start;
        assertThat(diff >= 3_500_000 && diff <= 3_700_000).as("expiry=" + diff).isTrue();
    }

    private static JwtProperties properties() {
        JwtProperties props = new JwtProperties();
        props.setSecret("mockx-test-secret-long-enough-for-hmac-256-key-0123456789abcdef");
        props.setExpireMinutes(60);
        return props;
    }
}
