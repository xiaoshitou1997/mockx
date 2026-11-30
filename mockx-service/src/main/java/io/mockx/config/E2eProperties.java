package io.mockx.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "mockx.e2e")
public class E2eProperties {

    private boolean enabled;
    private String username;
    private String password;
}
