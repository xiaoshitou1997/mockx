package io.mockx.service.service.protocol.http;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.service.protocol.http.HttpRequestSchemaValidator;

class HttpRequestSchemaValidatorTest {

    @Test
    void validate_validRequest_returnsNull() {
        Map<String, Object> schema = schema(field("age", "integer", true, "minimum", 18));
        Map<String, Object> payload = payload("age", "21");

        assertThat(HttpRequestSchemaValidator.validate(schema, payload)).isNull();
    }

    @Test
    void validate_missingRequiredField_returnsMessage() {
        Map<String, Object> schema = schema(field("name", "string", true));

        assertThat(HttpRequestSchemaValidator.validate(schema, payload())).isEqualTo("query parameter 'name' is required");
    }

    @Test
    void validate_wrongType_returnsMessage() {
        Map<String, Object> schema = schema(field("active", "boolean", false));

        assertThat(HttpRequestSchemaValidator.validate(schema, payload("active", "yes"))).isEqualTo("query parameter 'active' must be a boolean");
    }

    @Test
    void validate_outOfRangeNumber_returnsMessage() {
        Map<String, Object> schema = schema(field("count", "number", false, "maximum", 10));

        assertThat(HttpRequestSchemaValidator.validate(schema, payload("count", "11"))).isEqualTo("query parameter 'count' must be at most 10");
    }

    private Map<String, Object> schema(Map<String, Object>... fields) {
        Map<String, Object> schema = new HashMap<>();
        schema.put("queryParams", Arrays.asList(fields));
        schema.put("headers", Collections.emptyList());
        schema.put("body", mapOf("type", "object", "required", false, "properties", Collections.emptyList()));
        return schema;
    }

    private Map<String, Object> payload(Object... queryEntries) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("query_params", mapOf(queryEntries));
        payload.put("headers", Collections.emptyMap());
        payload.put("body", null);
        return payload;
    }

    private Map<String, Object> field(String name, String type, boolean required, Object... extras) {
        Map<String, Object> field = mapOf(extras);
        field.put("name", name);
        field.put("type", type);
        field.put("required", required);
        return field;
    }

    private Map<String, Object> mapOf(Object... entries) {
        Map<String, Object> map = new HashMap<>();
        for (int i = 0; i < entries.length; i += 2) {
            map.put(String.valueOf(entries[i]), entries[i + 1]);
        }
        return map;
    }
}
