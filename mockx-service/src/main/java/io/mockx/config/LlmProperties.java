package io.mockx.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "mockx.llm")
public class LlmProperties {

    /** 仅用于「未配置」前置检查（40005）；实际请求凭据由 spring.ai.openai 承载（同一环境变量）。 */
    private String apiKey;
    private LlmModel model = new LlmModel();
    private int readTimeoutMs;
    private int contextSummaryMessageLimit = 20;
    private int contextSummaryRecentMessages = 8;

    public void setContextSummaryMessageLimit(int contextSummaryMessageLimit) {
        this.contextSummaryMessageLimit = Math.max(2, contextSummaryMessageLimit);
    }

    public void setContextSummaryRecentMessages(int contextSummaryRecentMessages) {
        this.contextSummaryRecentMessages = Math.max(1, contextSummaryRecentMessages);
    }

    public boolean supportsVision() {
        return supportsInput("image");
    }

    public boolean supportsInput(String input) {
        return model != null && model.getInput() != null && model.getInput().contains(input);
    }
}
