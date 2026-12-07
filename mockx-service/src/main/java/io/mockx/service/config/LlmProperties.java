package io.mockx.service.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "mockx.llm")
public class LlmProperties {

    private LlmModel model;

    private int readTimeoutMs;

    private int retryMaxAttempts;

    private long retryBackoffMs;

    private int contextSummaryMessageLimit;

    private int contextSummaryRecentMessages;
}
