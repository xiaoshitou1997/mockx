package io.mockx.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Boot 4 默认序列化切到 Jackson 3（tools.jackson），不再自动配置 Jackson 2 ObjectMapper。
 * 项目内 JsonUtils / SecurityConfig / MatchUtils / TemplateSeeder / ManagementService
 * 均依赖 Jackson 2 API（jjwt-jackson 等三方库亦然），显式保留同一实例供注入使用；
 * HTTP 消息转换由 Boot 4 的 Jackson 3 承担，二者注解兼容（com.fasterxml 注解包不变）。
 */
@Configuration
public class JacksonConfig {

    @Bean
    public ObjectMapper objectMapper() {
        return new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }
}
