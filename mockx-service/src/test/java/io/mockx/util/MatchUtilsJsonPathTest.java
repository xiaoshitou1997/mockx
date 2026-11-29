package io.mockx.util;
import org.junit.jupiter.api.BeforeAll;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.mockx.util.JsonUtils;
import io.mockx.util.MatchUtils;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MatchUtilsJsonPathTest {
    @BeforeAll
    static void initMappers() {
        ObjectMapper mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);
        JsonUtils.setMapperForTesting(mapper);
        MatchUtils.setMapperForTesting(mapper);
    }


    @Test
    void matchesNestedJsonPathValue() {
        Map<String, Object> body = new HashMap<>();
        body.put("user", mapOf("id", 42, "roles", Arrays.asList("reader", "admin")));
        Map<String, Object> condition = mapOf("body", mapOf("jsonPath", "$.user.id", "equalTo", 42));

        assertTrue(MatchUtils.matches(condition, mapOf("body", body)));
        assertFalse(MatchUtils.matches(mapOf("body", mapOf("jsonPath", "$.user.id", "equalTo", 43)),
                mapOf("body", body)));
    }

    private static Map<String, Object> mapOf(Object... values) {
        Map<String, Object> result = new HashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            result.put((String) values[i], values[i + 1]);
        }
        return result;
    }
}
