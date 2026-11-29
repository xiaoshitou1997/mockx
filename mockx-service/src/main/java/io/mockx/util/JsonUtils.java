package io.mockx.util;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Map;

/**
 * Thin JSON facade over a single shared {@link ObjectMapper} (JacksonConfig carries
 * the bean; this holder carries the static entry point). Exists because JPA
 * AttributeConverters, protocol-layer objects (Netty handlers, protocol servers) and
 * other non-container call sites cannot use constructor injection; they reach the
 * mapper through this holder instead of building private instances.
 *
 * <p>The static mapper is initialized eagerly with the same configuration as the
 * bean and is replaced by the injected bean when the container starts — configuration
 * lives in one place ({@link #defaultMapper()}), so a call before container refresh
 * uses an identically configured instance. Test code runs without a container and
 * can inject via {@link #setMapperForTesting(ObjectMapper)}.</p>
 */
@Component
public class JsonUtils {

    private static volatile ObjectMapper mapper = defaultMapper();

    public JsonUtils(ObjectMapper objectMapper) {
        JsonUtils.mapper = objectMapper;
    }

    /**
     * Canonical Jackson 2 configuration, kept in lockstep with JacksonConfig:
     * JavaTimeModule (LocalDateTime-bearing DTOs persisted by Agent tool results),
     * ISO-8601 dates, lenient unknown properties (seed files, external payloads),
     * key-sorted canonical output (scene condition dedup).
     */
    static ObjectMapper defaultMapper() {
        return new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);
    }

    public static String write(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("JSON serialization failed", e);
        }
    }

    public static <T> T read(String json, Class<T> type) {
        if (StringUtils.isBlank(json)) {
            return null;
        }
        try {
            return mapper.readValue(json, type);
        } catch (Exception e) {
            throw new IllegalArgumentException("JSON deserialization failed", e);
        }
    }

    public static <T> T read(String json, TypeReference<T> type) {
        if (StringUtils.isBlank(json)) {
            return null;
        }
        try {
            return mapper.readValue(json, type);
        } catch (Exception e) {
            throw new IllegalArgumentException("JSON deserialization failed", e);
        }
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> readMap(String json) {
        if (StringUtils.isBlank(json)) {
            return Collections.emptyMap();
        }
        try {
            return mapper.readValue(json, Map.class);
        } catch (Exception e) {
            throw new IllegalArgumentException("JSON deserialization failed", e);
        }
    }

    public static JsonNode readTree(String json) {
        try {
            return mapper.readTree(json);
        } catch (Exception e) {
            throw new IllegalArgumentException("JSON parsing failed", e);
        }
    }

    public static JsonNode toTree(Object value) {
        return mapper.valueToTree(value);
    }

    public static <T> T convertValue(Object value, Class<T> type) {
        return mapper.convertValue(value, type);
    }

    public static <T> T convertValue(Object value, TypeReference<T> type) {
        return mapper.convertValue(value, type);
    }

    /** Test seam: pure unit tests run without the Spring container and inject the mapper explicitly. */
    public static void setMapperForTesting(ObjectMapper objectMapper) {
        mapper = objectMapper;
    }
}
