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
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MatchUtilsTest {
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
    void blankExpectedMatchesAnything() {
        assertTrue(MatchUtils.matches(null, "anything"));
        assertTrue(MatchUtils.matches("", "anything"));
    }

    @Test
    void scalarExactMatch() {
        assertTrue(MatchUtils.matches("abc", "abc"));
        assertFalse(MatchUtils.matches("abc", "abd"));
        assertTrue(MatchUtils.matches(5, 5));
        assertFalse(MatchUtils.matches(5, 6));
    }

    @Test
    void numericEqualityAcrossTypes() {
        assertTrue(MatchUtils.matches(42, 42.0));
        assertTrue(MatchUtils.matches(42L, "42"));
    }

    @Test
    void booleanMatch() {
        assertTrue(MatchUtils.matches(true, "true"));
        assertTrue(MatchUtils.matches(false, "false"));
        assertFalse(MatchUtils.matches(true, "false"));
    }

    @Test
    void mapSubsetMatch() {
        Map<String, Object> actual = mapOf("name", "alice", "age", 30, "extra", "x");
        assertTrue(MatchUtils.matches(mapOf("name", "alice"), actual));
        assertFalse(MatchUtils.matches(mapOf("name", "bob"), actual));
        assertFalse(MatchUtils.matches(mapOf("name", "alice", "age", 31), actual));
    }

    @Test
    void mapAgainstNonMapFails() {
        assertFalse(MatchUtils.matches(mapOf("a", "b"), "not-a-map"));
    }

    @Test
    void emptyValuesInExpectedIgnored() {
        Map<String, Object> actual = mapOf("name", "alice");
        assertTrue(MatchUtils.matches(mapOf("name", "alice", "ignore", ""), actual));
    }

    @Test
    void collectionContainsMatchingItems() {
        List<Object> actual = Arrays.asList("a", "b", "c");
        assertTrue(MatchUtils.matches(Arrays.asList("b", "a"), actual));
        assertFalse(MatchUtils.matches(Arrays.asList("a", "z"), actual));
    }

    @Test
    void collectionAgainstNonCollectionFails() {
        assertFalse(MatchUtils.matches(Arrays.asList("a"), "a"));
    }

    @Test
    void collectionWithMapSubsetItems() {
        List<Object> actual = Arrays.asList(mapOf("id", 1), mapOf("id", 2));
        assertTrue(MatchUtils.matches(Arrays.asList(mapOf("id", 2)), actual));
        assertFalse(MatchUtils.matches(Arrays.asList(mapOf("id", 9)), actual));
    }

    @Test
    void equalToOperator() {
        assertTrue(MatchUtils.matches(mapOf("equalTo", "abc"), "abc"));
        assertFalse(MatchUtils.matches(mapOf("equalTo", "xyz"), "abc"));
    }

    @Test
    void equalToIgnoringCaseOperator() {
        assertTrue(MatchUtils.matches(mapOf("equalToIgnoringCase", "ABC"), "abc"));
        assertFalse(MatchUtils.matches(mapOf("equalToIgnoringCase", "ABD"), "abc"));
    }

    @Test
    void matchesOperator() {
        assertTrue(MatchUtils.matches(mapOf("matches", "a.*"), "abc"));
        assertFalse(MatchUtils.matches(mapOf("matches", "b.*"), "abc"));
        assertFalse(MatchUtils.matches(mapOf("matches", "["), "abc"));
    }

    @Test
    void containsOperator() {
        assertTrue(MatchUtils.matches(mapOf("contains", "b"), "abc"));
        assertFalse(MatchUtils.matches(mapOf("contains", "z"), "abc"));
    }

    @Test
    void doesNotContainOperator() {
        assertTrue(MatchUtils.matches(mapOf("doesNotContain", "z"), "abc"));
        assertFalse(MatchUtils.matches(mapOf("doesNotContain", "b"), "abc"));
    }

    @Test
    void doesNotMatchOperator() {
        assertTrue(MatchUtils.matches(mapOf("doesNotMatch", "z.*"), "abc"));
        assertFalse(MatchUtils.matches(mapOf("doesNotMatch", "a.*"), "abc"));
        assertTrue(MatchUtils.matches(mapOf("doesNotMatch", "["), "abc"));
    }

    @Test
    void absentOperator() {
        assertTrue(MatchUtils.matches(mapOf("absent", true), null));
        assertFalse(MatchUtils.matches(mapOf("absent", true), "value"));
        assertTrue(MatchUtils.matches(mapOf("absent", false), "value"));
        assertFalse(MatchUtils.matches(mapOf("absent", false), null));
    }

    @Test
    void greaterThanOperator() {
        assertTrue(MatchUtils.matches(mapOf("greaterThan", 10), 11));
        assertFalse(MatchUtils.matches(mapOf("greaterThan", 10), 10));
    }

    @Test
    void lessThanOperator() {
        assertTrue(MatchUtils.matches(mapOf("lessThan", 10), 9));
        assertFalse(MatchUtils.matches(mapOf("lessThan", 10), 10));
    }

    @Test
    void beforeAfterOperator() {
        assertTrue(MatchUtils.matches(mapOf("before", "2026-02-01T00:00:00Z"), "2026-01-01T00:00:00Z"));
        assertTrue(MatchUtils.matches(mapOf("after", "2026-01-01T00:00:00Z"), "2026-02-01T00:00:00Z"));
        assertFalse(MatchUtils.matches(mapOf("before", "bad-date"), "2026-01-01T00:00:00Z"));
        assertFalse(MatchUtils.matches(mapOf("before", "2026-01-01T00:00:00Z"), "not-a-date"));
    }

    @Test
    void jsonPathOperatorWithEqualTo() {
        Map<String, Object> actual = mapOf("body", mapOf("user", mapOf("id", 42)));
        Map<String, Object> condition = mapOf("body", mapOf("jsonPath", "$.user.id", "equalTo", 42));

        assertTrue(MatchUtils.matches(condition, actual));
        assertFalse(MatchUtils.matches(mapOf("body", mapOf("jsonPath", "$.user.id", "equalTo", 43)), actual));
    }

    @Test
    void jsonPathMissingValueFails() {
        Map<String, Object> actual = mapOf("body", mapOf("user", mapOf("id", 42)));
        Map<String, Object> condition = mapOf("body", mapOf("jsonPath", "$.user.name", "equalTo", "x"));

        assertFalse(MatchUtils.matches(condition, actual));
    }

    @Test
    void mixedOperatorsAllMustPass() {
        assertTrue(MatchUtils.matches(mapOf("greaterThan", 10, "lessThan", 20), 15));
        assertFalse(MatchUtils.matches(mapOf("greaterThan", 10, "lessThan", 20), 25));
    }

    @Test
    void unknownOperatorFails() {
        assertFalse(MatchUtils.matches(mapOf("bogusOperator", "x"), "anything"));
    }

    @Test
    void nonOperatorMapFallsThroughToSubsetMatch() {
        Map<String, Object> actual = mapOf("op", "abc", "other", "x");
        assertTrue(MatchUtils.matches(mapOf("op", "abc"), actual));
    }

    @Test
    void canonicalConditionSortsAndPrunes() {
        Map<String, Object> condition = mapOf("b", "x", "a", "y", "empty", "");
        assertEquals("{\"a\":\"y\",\"b\":\"x\"}", MatchUtils.canonicalCondition(condition));
    }

    @Test
    void canonicalConditionNullBecomesEmpty() {
        assertEquals("{}", MatchUtils.canonicalCondition(null));
        assertEquals("{}", MatchUtils.canonicalCondition(Collections.emptyMap()));
    }

    @Test
    void canonicalConditionNested() {
        Map<String, Object> condition = mapOf("z", mapOf("n", 1, "m", 2));
        assertEquals("{\"z\":{\"m\":2,\"n\":1}}", MatchUtils.canonicalCondition(condition));
    }

    @Test
    void isBlankValue() {
        assertTrue(MatchUtils.isBlankValue(null));
        assertTrue(MatchUtils.isBlankValue(""));
        assertTrue(MatchUtils.isBlankValue(Collections.emptyList()));
        assertTrue(MatchUtils.isBlankValue(Collections.emptyMap()));
        assertFalse(MatchUtils.isBlankValue("x"));
        assertFalse(MatchUtils.isBlankValue(Arrays.asList("x")));
        assertFalse(MatchUtils.isBlankValue(mapOf("a", "b")));
        assertFalse(MatchUtils.isBlankValue(0));
        assertFalse(MatchUtils.isBlankValue(false));
    }

    private static Map<String, Object> mapOf(Object... values) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            result.put((String) values[i], values[i + 1]);
        }
        return result;
    }
}
