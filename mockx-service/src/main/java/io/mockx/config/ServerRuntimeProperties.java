package io.mockx.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "mockx.server-runtime")
public class ServerRuntimeProperties {

    private int cacheTtlSeconds = 3600;

    private int storeTtlHours = 24;
}
