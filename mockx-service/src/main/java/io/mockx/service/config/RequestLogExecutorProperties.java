package io.mockx.service.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;


@Data
@Component
@ConfigurationProperties(prefix = "mockx.request-log.executor")
public class RequestLogExecutorProperties {

    private int corePoolSize;

    private int maxPoolSize;

    private int queueCapacity;
}
