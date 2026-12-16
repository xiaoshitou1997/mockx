package io.mockx.service.service.protocol.templating;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import io.mockx.service.service.protocol.templating.PayloadInterpolator;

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

        assertThat(out).isEqualTo("method=POST path=/users/42 query=mockx header=abc-123");
    }

    @Test
    void interpolateBodyFields() {
        Map<String, Object> payload = requestPayload("body", mapOf("name", "alice", "age", 30));

        String out = (String) PayloadInterpolator.interpolate("${request.body.name}:${request.body.age}", payload);

        assertThat(out).isEqualTo("alice:30");
    }

    @Test
    void interpolatePathVariable() {
        Map<String, Object> payload = requestPayload(
                "path", "/users/42",
                "path_variables", mapOf("id", "42"));

        assertThat(PayloadInterpolator.interpolate("${request.path.id}", payload)).isEqualTo("42");
    }

    @Test
    void interpolatePathSegmentByIndexOnString() {
        Map<String, Object> payload = requestPayload("path", "/users/42/orders");

        assertThat(PayloadInterpolator.interpolate("${request.path.[1]}", payload)).isEqualTo("42");
        assertThat(PayloadInterpolator.interpolate("${request.path.[2]}", payload)).isEqualTo("orders");
    }

    @Test
    void interpolateArrayIndexOutOfBoundsLeavesOriginal() {
        Map<String, Object> payload = requestPayload("path", "/users");

        assertThat(PayloadInterpolator.interpolate("${request.path.[5]}", payload)).isEqualTo("${request.path.[5]}");
    }

    @Test
    void interpolateListIndex() {
        Map<String, Object> payload = requestPayload("body", mapOf("items", Arrays.asList("a", "b", "c")));

        assertThat(PayloadInterpolator.interpolate("${request.body.items.[1]}", payload)).isEqualTo("b");
    }

    @Test
    void interpolateMissingFieldLeavesOriginal() {
        Map<String, Object> payload = requestPayload("body", mapOf("name", "alice"));

        assertThat(PayloadInterpolator.interpolate("${request.body.missing}", payload)).isEqualTo("${request.body.missing}");
        assertThat(PayloadInterpolator.interpolate("${request.query.nope}", payload)).isEqualTo("${request.query.nope}");
    }

    @Test
    void jsonPathInterpolation() {
        Map<String, Object> payload = requestPayload("body", mapOf("user", mapOf("id", 42, "roles", Arrays.asList("reader", "admin"))));

        assertThat(PayloadInterpolator.interpolate("${jsonPath path='$.user.id'}", payload)).isEqualTo("42");
        assertThat(PayloadInterpolator.interpolate("${jsonPath path='$.user.roles[1]'}", payload)).isEqualTo("admin");
    }

    @Test
    void jsonPathFromQueryParamsSource() {
        Map<String, Object> payload = requestPayload("query_params", mapOf("filter", mapOf("status", "active")));

        assertThat(PayloadInterpolator.interpolate("${jsonPath path='$.filter.status' source='query_params'}", payload)).isEqualTo("active");
    }

    @Test
    void jsonPathBadPathLeavesOriginal() {
        Map<String, Object> payload = requestPayload("body", mapOf("user", mapOf("id", 42)));

        assertThat(PayloadInterpolator.interpolate("${jsonPath path='$.nope'}", payload)).isEqualTo("${jsonPath path='$.nope'}");
    }

    @Test
    void jsonPathMissingArgLeavesOriginal() {
        Map<String, Object> payload = requestPayload("body", mapOf("user", mapOf("id", 42)));

        assertThat(PayloadInterpolator.interpolate("${jsonPath}", payload)).isEqualTo("${jsonPath}");
    }

    @Test
    void uuidInterpolation() {
        String out = (String) PayloadInterpolator.interpolate("${uuid}", requestPayload("method", "GET"));
        assertThat(out.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")).isTrue();
    }

    @Test
    void nowDefaultFormat() {
        String out = (String) PayloadInterpolator.interpolate("${now}", requestPayload("method", "GET"));
        assertThat(OffsetDateTime.parse(out) != null).isTrue();
    }

    @Test
    void nowCustomFormat() {
        String out = (String) PayloadInterpolator.interpolate("${now format='yyyy-MM-dd'}", requestPayload("method", "GET"));
        assertThat(out.matches("\\d{4}-\\d{2}-\\d{2}")).isTrue();
    }

    @Test
    void nowEpochAndUnix() {
        String epoch = (String) PayloadInterpolator.interpolate("${now format='epoch'}", requestPayload("method", "GET"));
        String unix = (String) PayloadInterpolator.interpolate("${now format='unix'}", requestPayload("method", "GET"));
        assertThat(Long.parseLong(epoch) > 0).isTrue();
        assertThat(Long.parseLong(unix) > 0).isTrue();
    }

    @Test
    void nowWithOffset() {
        String out = (String) PayloadInterpolator.interpolate("${now offset='3 days' format='yyyy-MM-dd'}", requestPayload("method", "GET"));
        assertThat(out).isEqualTo(LocalDate.now().plusDays(3).toString());

        String back = (String) PayloadInterpolator.interpolate("${now offset='-24 hours' format='yyyy-MM-dd'}", requestPayload("method", "GET"));
        assertThat(back).isEqualTo(LocalDate.now().minusDays(1).toString());
    }

    @Test
    void nowWithValidFormatRendersTheFormattedDate() {
        String out = (String) PayloadInterpolator.interpolate("${now format='yyyy-MM-dd'}", requestPayload("method", "GET"));
        assertThat(OffsetDateTime.parse(out + "T00:00:00Z")).isNotNull();
    }

    @Test
    void nowInvalidFormatIsReported() {
        assertThatThrownBy(() -> PayloadInterpolator.interpolate("${now format='not-a-format'}", requestPayload("method", "GET")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Template date format is invalid");
    }

    @Test
    void nowInvalidOffsetIsReported() {
        assertThatThrownBy(() -> PayloadInterpolator.interpolate("${now offset='bogus' format='yyyy-MM-dd'}", requestPayload("method", "GET")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Template date offset is malformed");
    }

    @Test
    void randomValueDefault() {
        String out = (String) PayloadInterpolator.interpolate("${randomValue length=10}", requestPayload("method", "GET"));
        assertThat(out.length()).isEqualTo(10);
        assertThat(out.matches("[A-Za-z0-9]{10}")).isTrue();
    }

    @Test
    void randomValueTypes() {
        assertThat(((String) PayloadInterpolator.interpolate("${randomValue length=8 type='ALPHABETIC'}", requestPayload("method", "GET"))).length()).isEqualTo(8);
        assertThat(((String) PayloadInterpolator.interpolate("${randomValue length=5 type='NUMERIC'}", requestPayload("method", "GET"))).length()).isEqualTo(5);
        assertThat(((String) PayloadInterpolator.interpolate("${randomValue length=6 type='HEXADECIMAL'}", requestPayload("method", "GET"))).length()).isEqualTo(6);
        String uuid = (String) PayloadInterpolator.interpolate("${randomValue type='UUID'}", requestPayload("method", "GET"));
        assertThat(uuid.matches("[0-9a-f-]{36}")).isTrue();
    }

    @Test
    void randomValueUppercase() {
        String out = (String) PayloadInterpolator.interpolate("${randomValue length=12 type='ALPHANUMERIC' uppercase='true'}", requestPayload("method", "GET"));
        assertThat(out).isEqualTo(out.toUpperCase());
    }

    @Test
    void randomIntBounds() {
        String out = (String) PayloadInterpolator.interpolate("${randomInt lower=5 upper=5}", requestPayload("method", "GET"));
        assertThat(out).isEqualTo("5");
    }

    @Test
    void unknownExpressionLeavesOriginal() {
        Map<String, Object> payload = requestPayload("method", "GET");
        assertThat(PayloadInterpolator.interpolate("${nope}", payload)).isEqualTo("${nope}");
        assertThat(PayloadInterpolator.interpolate("${request}", payload)).isEqualTo("${request}");
    }

    @Test
    void noExpressionReturnsSameString() {
        Map<String, Object> payload = requestPayload("method", "GET");
        assertThat(PayloadInterpolator.interpolate("plain text no braces", payload)).isEqualTo("plain text no braces");
        assertThat(PayloadInterpolator.interpolate("has $ but no brace", payload)).isEqualTo("has $ but no brace");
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

        assertThat(result.get("static")).isEqualTo("value");
        assertThat(result.get("echo")).isEqualTo("7");
        assertThat(((List<?>) result.get("list")).get(0)).isEqualTo("7");
        assertThat(((List<?>) result.get("list")).get(1)).isEqualTo(1);
        assertThat(result.get("number")).isEqualTo(5);
    }

    @Test
    void interpolateDoesNotMutateInput() {
        Map<String, Object> payload = requestPayload("body", mapOf("id", 7));
        Map<String, Object> template = mapOf("echo", "${request.body.id}");

        PayloadInterpolator.interpolate(template, payload);

        assertThat(template.get("echo")).isEqualTo("${request.body.id}");
    }

    @Test
    void interpolatePayloadNullReturnsNull() {
        assertThat(PayloadInterpolator.interpolatePayload(null, requestPayload("method", "GET"))).isNull();
    }

    @Test
    void interpolatePayloadResult() {
        Map<String, Object> template = mapOf("echo", "${request.method}");
        Map<String, Object> result = PayloadInterpolator.interpolatePayload(template, requestPayload("method", "PUT"));
        assertThat(result.get("echo")).isEqualTo("PUT");
    }

    @Test
    void multipleExpressionsInOneString() {
        Map<String, Object> payload = requestPayload("method", "GET", "body", mapOf("name", "bob"));
        String out = (String) PayloadInterpolator.interpolate("${request.method}-${request.body.name}", payload);
        assertThat(out).isEqualTo("GET-bob");
    }

    @Test
    void argsWithDoubleQuotes() {
        Map<String, Object> payload = requestPayload("method", "GET");
        String out = (String) PayloadInterpolator.interpolate("${now format=\"yyyy-MM-dd\"}", payload);
        assertThat(out.matches("\\d{4}-\\d{2}-\\d{2}")).isTrue();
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
