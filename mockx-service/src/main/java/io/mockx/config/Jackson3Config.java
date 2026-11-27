package io.mockx.config;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.DeserializationFeature;

/**
 * Boot 4 默认序列化为 Jackson 3，其 FAIL_ON_NULL_FOR_PRIMITIVES 默认开启：
 * 请求体缺失 boolean/int 字段（如 CreateServerRequest.tlsEnabled）会直接 400。
 * Jackson 2 时代默认宽容（缺字段取默认值），此处恢复该行为以保持 API 契约不变。
 */
@Configuration
public class Jackson3Config {

    @Bean
    public JsonMapperBuilderCustomizer lenientNullForPrimitivesCustomizer() {
        return builder -> builder.disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES);
    }
}
