package io.mockx.common.util;
import org.junit.jupiter.api.BeforeAll;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.SerializationFeature;
import io.mockx.common.util.JsonUtils;
import io.mockx.common.util.MatchUtils;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MatchUtilsTest {
    @BeforeAll
    static void initMappers() {
        JsonMapper mapper = JsonMapper.builder()
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .build();
        JsonUtils.setMapperForTesting(mapper);
        MatchUtils.setMapperForTesting(mapper);
    }

    @Test
    void blankExpectedMatchesAnything() {
        assertThat(MatchUtils.matches(null, "anything")).isTrue();
        assertThat(MatchUtils.matches("", "anything")).isTrue();
    }

    @Test
    void scalarExactMatch() {
        assertThat(MatchUtils.matches("abc", "abc")).isTrue();
        assertThat(MatchUtils.matches("abc", "abd")).isFalse();
        assertThat(MatchUtils.matches(5, 5)).isTrue();
        assertThat(MatchUtils.matches(5, 6)).isFalse();
    }

    @Test
    void numericEqualityAcrossTypes() {
        assertThat(MatchUtils.matches(42, 42.0)).isTrue();
        assertThat(MatchUtils.matches(42L, "42")).isTrue();
    }

    @Test
    void booleanMatch() {
        assertThat(MatchUtils.matches(true, "true")).isTrue();
        assertThat(MatchUtils.matches(false, "false")).isTrue();
        assertThat(MatchUtils.matches(true, "false")).isFalse();
    }

    @Test
    void mapSubsetMatch() {
        Map<String, Object> actual = mapOf("name", "alice", "age", 30, "extra", "x");
        assertThat(MatchUtils.matches(mapOf("name", "alice"), actual)).isTrue();
        assertThat(MatchUtils.matches(mapOf("name", "bob"), actual)).isFalse();
        assertThat(MatchUtils.matches(mapOf("name", "alice", "age", 31), actual)).isFalse();
    }

    @Test
    void mapAgainstNonMapFails() {
        assertThat(MatchUtils.matches(mapOf("a", "b"), "not-a-map")).isFalse();
    }

    @Test
    void emptyValuesInExpectedIgnored() {
        Map<String, Object> actual = mapOf("name", "alice");
        assertThat(MatchUtils.matches(mapOf("name", "alice", "ignore", ""), actual)).isTrue();
    }

    @Test
    void collectionContainsMatchingItems() {
        List<Object> actual = Arrays.asList("a", "b", "c");
        assertThat(MatchUtils.matches(Arrays.asList("b", "a"), actual)).isTrue();
        assertThat(MatchUtils.matches(Arrays.asList("a", "z"), actual)).isFalse();
    }

    @Test
    void collectionAgainstNonCollectionFails() {
        assertThat(MatchUtils.matches(Arrays.asList("a"), "a")).isFalse();
    }

    @Test
    void collectionWithMapSubsetItems() {
        List<Object> actual = Arrays.asList(mapOf("id", 1), mapOf("id", 2));
        assertThat(MatchUtils.matches(Arrays.asList(mapOf("id", 2)), actual)).isTrue();
        assertThat(MatchUtils.matches(Arrays.asList(mapOf("id", 9)), actual)).isFalse();
    }

    @Test
    void equalToOperator() {
        assertThat(MatchUtils.matches(mapOf("equalTo", "abc"), "abc")).isTrue();
        assertThat(MatchUtils.matches(mapOf("equalTo", "xyz"), "abc")).isFalse();
    }

    @Test
    void equalToIgnoringCaseOperator() {
        assertThat(MatchUtils.matches(mapOf("equalToIgnoringCase", "ABC"), "abc")).isTrue();
        assertThat(MatchUtils.matches(mapOf("equalToIgnoringCase", "ABD"), "abc")).isFalse();
    }

    @Test
    void matchesOperator() {
        assertThat(MatchUtils.matches(mapOf("matches", "a.*"), "abc")).isTrue();
        assertThat(MatchUtils.matches(mapOf("matches", "b.*"), "abc")).isFalse();
    }

    @Test
    void matchesOperatorRejectsInvalidRegex() {
        assertThatThrownBy(() -> MatchUtils.matches(mapOf("matches", "["), "abc"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Scene condition regex is invalid");
    }

    @Test
    void containsOperator() {
        assertThat(MatchUtils.matches(mapOf("contains", "b"), "abc")).isTrue();
        assertThat(MatchUtils.matches(mapOf("contains", "z"), "abc")).isFalse();
    }

    @Test
    void doesNotContainOperator() {
        assertThat(MatchUtils.matches(mapOf("doesNotContain", "z"), "abc")).isTrue();
        assertThat(MatchUtils.matches(mapOf("doesNotContain", "b"), "abc")).isFalse();
    }

    @Test
    void doesNotMatchOperator() {
        assertThat(MatchUtils.matches(mapOf("doesNotMatch", "z.*"), "abc")).isTrue();
        assertThat(MatchUtils.matches(mapOf("doesNotMatch", "a.*"), "abc")).isFalse();
    }

    @Test
    void doesNotMatchOperatorRejectsInvalidRegex() {
        assertThatThrownBy(() -> MatchUtils.matches(mapOf("doesNotMatch", "["), "abc"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Scene condition regex is invalid");
    }

    @Test
    void absentOperator() {
        assertThat(MatchUtils.matches(mapOf("absent", true), null)).isTrue();
        assertThat(MatchUtils.matches(mapOf("absent", true), "value")).isFalse();
        assertThat(MatchUtils.matches(mapOf("absent", false), "value")).isTrue();
        assertThat(MatchUtils.matches(mapOf("absent", false), null)).isFalse();
    }

    @Test
    void greaterThanOperator() {
        assertThat(MatchUtils.matches(mapOf("greaterThan", 10), 11)).isTrue();
        assertThat(MatchUtils.matches(mapOf("greaterThan", 10), 10)).isFalse();
    }

    @Test
    void lessThanOperator() {
        assertThat(MatchUtils.matches(mapOf("lessThan", 10), 9)).isTrue();
        assertThat(MatchUtils.matches(mapOf("lessThan", 10), 10)).isFalse();
    }

    @Test
    void beforeAfterOperator() {
        assertThat(MatchUtils.matches(mapOf("before", "2026-02-01T00:00:00Z"), "2026-01-01T00:00:00Z")).isTrue();
        assertThat(MatchUtils.matches(mapOf("after", "2026-01-01T00:00:00Z"), "2026-02-01T00:00:00Z")).isTrue();
    }

    @Test
    void beforeOperatorRejectsUnparsableExpectedDate() {
        assertThatThrownBy(() -> MatchUtils.matches(mapOf("before", "bad-date"), "2026-01-01T00:00:00Z"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Scene condition date comparison failed");
    }

    @Test
    void beforeOperatorRejectsUnparsableActualDate() {
        assertThatThrownBy(() -> MatchUtils.matches(mapOf("before", "2026-01-01T00:00:00Z"), "not-a-date"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Scene condition date comparison failed");
    }

    @Test
    void jsonPathOperatorWithEqualTo() {
        Map<String, Object> actual = mapOf("body", mapOf("user", mapOf("id", 42)));
        Map<String, Object> condition = mapOf("body", mapOf("jsonPath", "$.user.id", "equalTo", 42));

        assertThat(MatchUtils.matches(condition, actual)).isTrue();
        assertThat(MatchUtils.matches(mapOf("body", mapOf("jsonPath", "$.user.id", "equalTo", 43)), actual)).isFalse();
    }

    @Test
    void jsonPathMissingValueFails() {
        Map<String, Object> actual = mapOf("body", mapOf("user", mapOf("id", 42)));
        Map<String, Object> condition = mapOf("body", mapOf("jsonPath", "$.user.name", "equalTo", "x"));

        assertThat(MatchUtils.matches(condition, actual)).isFalse();
    }

    @Test
    void mixedOperatorsAllMustPass() {
        assertThat(MatchUtils.matches(mapOf("greaterThan", 10, "lessThan", 20), 15)).isTrue();
        assertThat(MatchUtils.matches(mapOf("greaterThan", 10, "lessThan", 20), 25)).isFalse();
    }

    @Test
    void unknownOperatorFails() {
        assertThat(MatchUtils.matches(mapOf("bogusOperator", "x"), "anything")).isFalse();
    }

    @Test
    void nonOperatorMapFallsThroughToSubsetMatch() {
        Map<String, Object> actual = mapOf("op", "abc", "other", "x");
        assertThat(MatchUtils.matches(mapOf("op", "abc"), actual)).isTrue();
    }

    @Test
    void canonicalConditionSortsAndPrunes() {
        Map<String, Object> condition = mapOf("b", "x", "a", "y", "empty", "");
        assertThat(MatchUtils.canonicalCondition(condition)).isEqualTo("{\"a\":\"y\",\"b\":\"x\"}");
    }

    @Test
    void canonicalConditionNullBecomesEmpty() {
        assertThat(MatchUtils.canonicalCondition(null)).isEqualTo("{}");
        assertThat(MatchUtils.canonicalCondition(Collections.emptyMap())).isEqualTo("{}");
    }

    @Test
    void canonicalConditionNested() {
        Map<String, Object> condition = mapOf("z", mapOf("n", 1, "m", 2));
        assertThat(MatchUtils.canonicalCondition(condition)).isEqualTo("{\"z\":{\"m\":2,\"n\":1}}");
    }

    @Test
    void isBlankValue() {
        assertThat(MatchUtils.isBlankValue(null)).isTrue();
        assertThat(MatchUtils.isBlankValue("")).isTrue();
        assertThat(MatchUtils.isBlankValue(Collections.emptyList())).isTrue();
        assertThat(MatchUtils.isBlankValue(Collections.emptyMap())).isTrue();
        assertThat(MatchUtils.isBlankValue("x")).isFalse();
        assertThat(MatchUtils.isBlankValue(Arrays.asList("x"))).isFalse();
        assertThat(MatchUtils.isBlankValue(mapOf("a", "b"))).isFalse();
        assertThat(MatchUtils.isBlankValue(0)).isFalse();
        assertThat(MatchUtils.isBlankValue(false)).isFalse();
    }

    private static Map<String, Object> mapOf(Object... values) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            result.put((String) values[i], values[i + 1]);
        }
        return result;
    }
}
