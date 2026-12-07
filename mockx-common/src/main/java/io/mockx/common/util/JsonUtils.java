package io.mockx.common.util;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.Collections;
import java.util.Map;

@Component
public class JsonUtils {

    private static volatile JsonMapper mapper = defaultMapper();

    public JsonUtils(JsonMapper jsonMapper) {
        JsonUtils.mapper = jsonMapper;
    }

    static JsonMapper defaultMapper() {
        return JsonMapper.builder().build();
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

    public static <T> T convertValue(Object value, Class<T> type) {
        return mapper.convertValue(value, type);
    }

    public static <T> T convertValue(Object value, TypeReference<T> type) {
        return mapper.convertValue(value, type);
    }

    public static void setMapperForTesting(JsonMapper jsonMapper) {
        mapper = jsonMapper;
    }
}
