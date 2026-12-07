package io.mockx.service.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;


@Data
@Component
@ConfigurationProperties(prefix = "mockx.jwt")
public class JwtProperties {
    private String secret;

    private long expireMinutes;
}
