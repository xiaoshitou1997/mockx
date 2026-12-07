package io.mockx.common.util;
import org.junit.jupiter.api.BeforeAll;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.SerializationFeature;
import io.mockx.common.util.JsonUtils;
import io.mockx.common.util.MatchUtils;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MatchUtilsJsonPathTest {
    @BeforeAll
    static void initMappers() {
        JsonMapper mapper = JsonMapper.builder()
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .build();
        JsonUtils.setMapperForTesting(mapper);
        MatchUtils.setMapperForTesting(mapper);
    }

    @Test
    void matchesNestedJsonPathValue() {
        Map<String, Object> body = new HashMap<>();
        body.put("user", mapOf("id", 42, "roles", Arrays.asList("reader", "admin")));
        Map<String, Object> condition = mapOf("body", mapOf("jsonPath", "$.user.id", "equalTo", 42));

        assertThat(MatchUtils.matches(condition, mapOf("body", body))).isTrue();
        assertThat(MatchUtils.matches(mapOf("body", mapOf("jsonPath", "$.user.id", "equalTo", 43)), mapOf("body", body))).isFalse();
    }

    private static Map<String, Object> mapOf(Object... values) {
        Map<String, Object> result = new HashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            result.put((String) values[i], values[i + 1]);
        }
        return result;
    }
}
