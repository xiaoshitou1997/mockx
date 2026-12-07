package io.mockx.service.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

import org.springframework.ai.openai.http.okhttp.OpenAiHttpClientBuilderCustomizer;
import io.mockx.service.config.LlmProperties;


@Configuration
public class RestClientConfig {

    @Bean
    public RestClient.Builder restClientBuilder(LlmProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(properties.getReadTimeoutMs());
        return RestClient.builder().requestFactory(factory);
    }

    @Bean
    public OpenAiHttpClientBuilderCustomizer llmHttpClientTimeoutCustomizer(
            LlmProperties properties) {
        return builder -> builder.timeout(Duration.ofMillis(properties.getReadTimeoutMs()));
    }
}
