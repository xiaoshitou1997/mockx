package io.mockx.protocol.templating;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PayloadInterpolatorTest {

    @Test
    void interpolateSimpleRequestFields() {
        Map<String, Object> payload = requestPayload(
                "method", "POST",
                "path", "/users/42",
                "query_params", mapOf("search", "mockx"),
                "headers", mapOf("x-request-id", "abc-123"));

        String out = (String) PayloadInterpolator.interpolate(
                "method=${request.method} path=${request.path} query=${request.query.search} header=${request.headers.x-request-id}",
                payload);

        assertEquals("method=POST path=/users/42 query=mockx header=abc-123", out);
    }

    @Test
    void interpolateBodyFields() {
        Map<String, Object> payload = requestPayload("body", mapOf("name", "alice", "age", 30));

        String out = (String) PayloadInterpolator.interpolate("${request.body.name}:${request.body.age}", payload);

        assertEquals("alice:30", out);
    }

    @Test
    void interpolatePathVariable() {
        Map<String, Object> payload = requestPayload(
                "path", "/users/42",
                "path_variables", mapOf("id", "42"));

        assertEquals("42", PayloadInterpolator.interpolate("${request.path.id}", payload));
    }

    @Test
    void interpolatePathSegmentByIndexOnString() {
        Map<String, Object> payload = requestPayload("path", "/users/42/orders");

        assertEquals("42", PayloadInterpolator.interpolate("${request.path.[1]}", payload));
        assertEquals("orders", PayloadInterpolator.interpolate("${request.path.[2]}", payload));
    }

    @Test
    void interpolateArrayIndexOutOfBoundsLeavesOriginal() {
        Map<String, Object> payload = requestPayload("path", "/users");

        assertEquals("${request.path.[5]}", PayloadInterpolator.interpolate("${request.path.[5]}", payload));
    }

    @Test
    void interpolateListIndex() {
        Map<String, Object> payload = requestPayload("body", mapOf("items", Arrays.asList("a", "b", "c")));

        assertEquals("b", PayloadInterpolator.interpolate("${request.body.items.[1]}", payload));
    }

    @Test
    void interpolateMissingFieldLeavesOriginal() {
        Map<String, Object> payload = requestPayload("body", mapOf("name", "alice"));

        assertEquals("${request.body.missing}", PayloadInterpolator.interpolate("${request.body.missing}", payload));
        assertEquals("${request.query.nope}", PayloadInterpolator.interpolate("${request.query.nope}", payload));
    }

    @Test
    void jsonPathInterpolation() {
        Map<String, Object> payload = requestPayload("body", mapOf("user", mapOf("id", 42, "roles", Arrays.asList("reader", "admin"))));

        assertEquals("42", PayloadInterpolator.interpolate("${jsonPath path='$.user.id'}", payload));
        assertEquals("admin", PayloadInterpolator.interpolate("${jsonPath path='$.user.roles[1]'}", payload));
    }

    @Test
    void jsonPathFromQueryParamsSource() {
        Map<String, Object> payload = requestPayload("query_params", mapOf("filter", mapOf("status", "active")));

        assertEquals("active", PayloadInterpolator.interpolate("${jsonPath path='$.filter.status' source='query_params'}", payload));
    }

    @Test
    void jsonPathBadPathLeavesOriginal() {
        Map<String, Object> payload = requestPayload("body", mapOf("user", mapOf("id", 42)));

        assertEquals("${jsonPath path='$.nope'}", PayloadInterpolator.interpolate("${jsonPath path='$.nope'}", payload));
    }

    @Test
    void jsonPathMissingArgLeavesOriginal() {
        Map<String, Object> payload = requestPayload("body", mapOf("user", mapOf("id", 42)));

        assertEquals("${jsonPath}", PayloadInterpolator.interpolate("${jsonPath}", payload));
    }

    @Test
    void uuidInterpolation() {
        String out = (String) PayloadInterpolator.interpolate("${uuid}", requestPayload("method", "GET"));
        assertTrue(out.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"));
    }

    @Test
    void nowDefaultFormat() {
        String out = (String) PayloadInterpolator.interpolate("${now}", requestPayload("method", "GET"));
        assertTrue(OffsetDateTime.parse(out) != null);
    }

    @Test
    void nowCustomFormat() {
        String out = (String) PayloadInterpolator.interpolate("${now format='yyyy-MM-dd'}", requestPayload("method", "GET"));
        assertTrue(out.matches("\\d{4}-\\d{2}-\\d{2}"));
    }

    @Test
    void nowEpochAndUnix() {
        String epoch = (String) PayloadInterpolator.interpolate("${now format='epoch'}", requestPayload("method", "GET"));
        String unix = (String) PayloadInterpolator.interpolate("${now format='unix'}", requestPayload("method", "GET"));
        assertTrue(Long.parseLong(epoch) > 0);
        assertTrue(Long.parseLong(unix) > 0);
    }

    @Test
    void nowWithOffset() {
        String out = (String) PayloadInterpolator.interpolate("${now offset='3 days' format='yyyy-MM-dd'}", requestPayload("method", "GET"));
        assertEquals(LocalDate.now().plusDays(3).toString(), out);

        String back = (String) PayloadInterpolator.interpolate("${now offset='-24 hours' format='yyyy-MM-dd'}", requestPayload("method", "GET"));
        assertEquals(LocalDate.now().minusDays(1).toString(), back);
    }

    @Test
    void nowInvalidFormatFallsBackToIso() {
        String out = (String) PayloadInterpolator.interpolate("${now format='not-a-format'}", requestPayload("method", "GET"));
        assertTrue(OffsetDateTime.parse(out) != null);
    }

    @Test
    void nowInvalidOffsetKeepsNow() {
        String out = (String) PayloadInterpolator.interpolate("${now offset='bogus' format='yyyy-MM-dd'}", requestPayload("method", "GET"));
        assertEquals(LocalDate.now().toString(), out);
    }

    @Test
    void randomValueDefault() {
        String out = (String) PayloadInterpolator.interpolate("${randomValue length=10}", requestPayload("method", "GET"));
        assertEquals(10, out.length());
        assertTrue(out.matches("[A-Za-z0-9]{10}"));
    }

    @Test
    void randomValueTypes() {
        assertEquals(8, ((String) PayloadInterpolator.interpolate("${randomValue length=8 type='ALPHABETIC'}", requestPayload("method", "GET"))).length());
        assertEquals(5, ((String) PayloadInterpolator.interpolate("${randomValue length=5 type='NUMERIC'}", requestPayload("method", "GET"))).length());
        assertEquals(6, ((String) PayloadInterpolator.interpolate("${randomValue length=6 type='HEXADECIMAL'}", requestPayload("method", "GET"))).length());
        String uuid = (String) PayloadInterpolator.interpolate("${randomValue type='UUID'}", requestPayload("method", "GET"));
        assertTrue(uuid.matches("[0-9a-f-]{36}"));
    }

    @Test
    void randomValueUppercase() {
        String out = (String) PayloadInterpolator.interpolate("${randomValue length=12 type='ALPHANUMERIC' uppercase='true'}", requestPayload("method", "GET"));
        assertEquals(out.toUpperCase(), out);
    }

    @Test
    void randomIntBounds() {
        String out = (String) PayloadInterpolator.interpolate("${randomInt lower=5 upper=5}", requestPayload("method", "GET"));
        assertEquals("5", out);
    }

    @Test
    void unknownExpressionLeavesOriginal() {
        Map<String, Object> payload = requestPayload("method", "GET");
        assertEquals("${nope}", PayloadInterpolator.interpolate("${nope}", payload));
        assertEquals("${request}", PayloadInterpolator.interpolate("${request}", payload));
    }

    @Test
    void noExpressionReturnsSameString() {
        Map<String, Object> payload = requestPayload("method", "GET");
        assertEquals("plain text no braces", PayloadInterpolator.interpolate("plain text no braces", payload));
        assertEquals("has $ but no brace", PayloadInterpolator.interpolate("has $ but no brace", payload));
    }

    @Test
    void interpolateNestedStructure() {
        Map<String, Object> payload = requestPayload("body", mapOf("id", 7));

        Map<String, Object> template = new LinkedHashMap<>();
        template.put("static", "value");
        template.put("echo", "${request.body.id}");
        List<Object> list = new ArrayList<>();
        list.add("${request.body.id}");
        list.add(1);
        template.put("list", list);
        template.put("number", 5);

        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) PayloadInterpolator.interpolate(template, payload);

        assertEquals("value", result.get("static"));
        assertEquals("7", result.get("echo"));
        assertEquals("7", ((List<?>) result.get("list")).get(0));
        assertEquals(1, ((List<?>) result.get("list")).get(1));
        assertEquals(5, result.get("number"));
    }

    @Test
    void interpolateDoesNotMutateInput() {
        Map<String, Object> payload = requestPayload("body", mapOf("id", 7));
        Map<String, Object> template = mapOf("echo", "${request.body.id}");

        PayloadInterpolator.interpolate(template, payload);

        assertEquals("${request.body.id}", template.get("echo"));
    }

    @Test
    void interpolatePayloadNullReturnsNull() {
        assertNull(PayloadInterpolator.interpolatePayload(null, requestPayload("method", "GET")));
    }

    @Test
    void interpolatePayloadResult() {
        Map<String, Object> template = mapOf("echo", "${request.method}");
        Map<String, Object> result = PayloadInterpolator.interpolatePayload(template, requestPayload("method", "PUT"));
        assertEquals("PUT", result.get("echo"));
    }

    @Test
    void multipleExpressionsInOneString() {
        Map<String, Object> payload = requestPayload("method", "GET", "body", mapOf("name", "bob"));
        String out = (String) PayloadInterpolator.interpolate("${request.method}-${request.body.name}", payload);
        assertEquals("GET-bob", out);
    }

    @Test
    void argsWithDoubleQuotes() {
        Map<String, Object> payload = requestPayload("method", "GET");
        String out = (String) PayloadInterpolator.interpolate("${now format=\"yyyy-MM-dd\"}", payload);
        assertTrue(out.matches("\\d{4}-\\d{2}-\\d{2}"));
    }

    private static Map<String, Object> requestPayload(Object... values) {
        Map<String, Object> result = new HashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            result.put((String) values[i], values[i + 1]);
        }
        return result;
    }

    private static Map<String, Object> mapOf(Object... values) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            result.put((String) values[i], values[i + 1]);
        }
        return result;
    }
}
