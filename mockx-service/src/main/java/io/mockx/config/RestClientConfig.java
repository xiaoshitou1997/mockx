package io.mockx.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

@Configuration
public class RestClientConfig {

    /**
     * LLM 上游读超时（毫秒）。默认 180s 在轻量推理模型上会撞顶：
     * 工具调用环一问多轮、每轮都可触发上游慢响应，SocketTimeout 会以未处理
     * ResourceAccessException 形式冒泡成 500。可用 MOCKX_LLM_READ_TIMEOUT_MS 覆盖。
     */
    @Bean
    public RestTemplate restTemplate(
            @org.springframework.beans.factory.annotation.Value("${mockx.llm.read-timeout-ms:300000}") long readTimeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(15000);
        factory.setReadTimeout((int) readTimeoutMs);
        return new RestTemplate(factory);
    }
}
