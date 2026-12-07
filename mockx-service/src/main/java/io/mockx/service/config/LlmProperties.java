package io.mockx.service.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import io.mockx.service.config.LlmModel;


@Data
@Component
@ConfigurationProperties(prefix = "mockx.llm")
public class LlmProperties {

    private String apiKey;

    private LlmModel model;

    private int readTimeoutMs;

    private int retryMaxAttempts;

    private long retryBackoffMs;

    private int contextSummaryMessageLimit;

    private int contextSummaryRecentMessages;

    public boolean supportsVision() {
        return supportsInput("image");
    }

    public boolean supportsInput(String input) {
        return model != null && model.getInput() != null && model.getInput().contains(input);
    }
}
