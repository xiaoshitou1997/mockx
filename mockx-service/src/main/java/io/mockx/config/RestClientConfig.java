package io.mockx.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * 应用 HTTP 客户端配置：
 * 1. restClientBuilder —— 业务侧 HTTP 探测（Mock 方案校验）共用，超时取 mockx.llm.read-timeout-ms；
 * 2. OpenAiHttpClientBuilderCustomizer —— Spring AI 2.1 模型客户端（OpenAI 官方 SDK/okhttp）的
 *    请求超时注入点，默认 10 分钟级超时不可接受，显式对齐 LLM 读超时。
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
    public org.springframework.ai.openai.http.okhttp.OpenAiHttpClientBuilderCustomizer llmHttpClientTimeoutCustomizer(
            LlmProperties properties) {
        return builder -> builder.timeout(Duration.ofMillis(properties.getReadTimeoutMs()));
    }
}
