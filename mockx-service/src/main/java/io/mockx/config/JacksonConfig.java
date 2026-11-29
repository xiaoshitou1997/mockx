package io.mockx.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Shared Jackson 2 ObjectMapper bean.
 *
 * <p>Boot 4 moved HTTP message conversion to Jackson 3 (tools.jackson); this bean keeps
 * a single Jackson 2 instance for code that still relies on the Jackson 2 API
 * (JsonUtils, converters, jjwt-jackson and other third-party libraries). The instance
 * carries the union of previously scattered local configurations: JavaTimeModule for
 * LocalDateTime-bearing DTOs (Agent tool results persisted to DB), ISO-8601 date
 * output, lenient unknown properties (seed files and external payloads), and
 * key-sorted canonical output (scene condition dedup).</p>
 */
@Configuration
public class JacksonConfig {

    @Bean
    public ObjectMapper objectMapper() {
        return new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);
    }
}
