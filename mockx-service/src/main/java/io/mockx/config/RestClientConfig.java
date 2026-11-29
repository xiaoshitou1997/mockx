package io.mockx.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

import org.springframework.ai.openai.http.okhttp.OpenAiHttpClientBuilderCustomizer;
/**
 * Application HTTP client configuration:
 * 1. restClientBuilder — shared by business-side HTTP probing (mock plan validation), with the timeout taken from mockx.llm.read-timeout-ms;
 * 2. OpenAiHttpClientBuilderCustomizer — the request timeout injection point for the Spring AI 2.1 model client
 *    (OpenAI official SDK/okhttp); the default 10-minute-scale timeout is unacceptable, so it is explicitly aligned with the LLM read timeout.
 */
@Configuration
public class RestClientConfig {

    @Bean
    public RestClient.Builder restClientBuilder(LlmProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setReadTimeout(properties.getReadTimeoutMs());
        return RestClient.builder().requestFactory(factory);
    }

    @Bean
    public OpenAiHttpClientBuilderCustomizer llmHttpClientTimeoutCustomizer(
            LlmProperties properties) {
        return builder -> builder.timeout(Duration.ofMillis(properties.getReadTimeoutMs()));
    }
}
