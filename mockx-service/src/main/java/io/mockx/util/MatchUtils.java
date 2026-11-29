package io.mockx.util;

import java.util.ArrayList;
import java.time.ZonedDateTime;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import org.springframework.stereotype.Component;
import static io.mockx.util.JsonUtils.defaultMapper;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Scene condition evaluation: blank values ignored, exact matching for simple types, subset matching for objects, containment matching for arrays,
 * plus WireMock-style operators (matches/contains/absent/doesNotContain/doesNotMatch/
 * greaterThan/lessThan/before/after, etc.).
 */
@Component
public class MatchUtils {

    private static volatile ObjectMapper canonicalMapper = defaultMapper();

    public MatchUtils(ObjectMapper objectMapper) {
        MatchUtils.canonicalMapper = objectMapper;
    }

    /**
     * Recognized operator keys. If every key of a condition leaf node's Map is in this set, it is matched as operators.
     */
    private static final Set<String> OPERATORS = new HashSet<>(Arrays.asList(
            "equalTo", "equalToIgnoringCase", "matches", "contains", "doesNotContain",
            "doesNotMatch", "absent", "greaterThan", "lessThan", "before", "after", "jsonPath"
    ));

    /**
     * Normalizes a condition into its canonical string, used to detect exact duplicate Scenes under the same Endpoint.
     * Recursively sorts by key and prunes blank values; structurally identical conditions yield the same string.
     */
    public static String canonicalCondition(Map<String, Object> condition) {
        try {
            Object pruned = prune(condition);
            Object root = pruned == null ? new TreeMap<String, Object>() : pruned;
            return canonicalMapper.writeValueAsString(root);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to compute condition canonical form", e);
        }
    }

    /**
     * Determines whether the actual request satisfies the match conditions (subset matching + operator matching).
     */
    public static boolean matches(Object expected, Object actual) {
        if (isBlankValue(expected)) {
            return true;
        }
        if (expected instanceof Map<?, ?>) {
            Map<?, ?> expectedMap = (Map<?, ?>) expected;
            if (isOperatorMap(expectedMap)) {
                return applyOperators(expectedMap, actual);
            }
            if (!(actual instanceof Map<?, ?>)) {
                return false;
            }
            Map<?, ?> actualMap = (Map<?, ?>) actual;
            for (Map.Entry<?, ?> entry : expectedMap.entrySet()) {
                Object expVal = entry.getValue();
                if (isBlankValue(expVal)) {
                    continue;
                }
                Object actVal = actualMap.get(entry.getKey());
                if (!matches(expVal, actVal)) {
                    return false;
                }
            }
            return true;
        }
        if (expected instanceof Collection<?>) {
            Collection<?> expectedList = (Collection<?>) expected;
            if (!(actual instanceof Collection<?>)) {
                return false;
            }
            Collection<?> actualList = (Collection<?>) actual;
            for (Object expItem : expectedList) {
                boolean found = false;
                for (Object actItem : actualList) {
                    if (matches(expItem, actItem)) {
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    return false;
                }
            }
            return true;
        }
        return scalarEquals(expected, actual);
    }

    /**
     * All keys of the Map are in the known operator set -> treat it as an operator Map.
     */
    private static boolean isOperatorMap(Map<?, ?> map) {
        if (map.isEmpty()) return false;
        for (Object k : map.keySet()) {
            if (!OPERATORS.contains(String.valueOf(k))) return false;
        }
        return true;
    }



    /**
     * Applies operators to the actual value.
     */
    private static boolean applyOperators(Map<?, ?> ops, Object actual) {
        Object value = actual;
        for (Map.Entry<?, ?> e : ops.entrySet()) {
            if ("jsonPath".equals(e.getKey())) {
                value = readJsonPath(actual, String.valueOf(e.getValue()));
                if (value == null) {
                    return false;
                }
                break;
            }
        }
        for (Map.Entry<?, ?> e : ops.entrySet()) {
            if ("absent".equals(e.getKey())) {
                boolean expectAbsent = Boolean.TRUE.equals(e.getValue());
                return expectAbsent ? isBlankValue(value) : !isBlankValue(value);
            }
        }
        for (Map.Entry<?, ?> e : ops.entrySet()) {
            String op = String.valueOf(e.getKey());
            if ("jsonPath".equals(op)) {
                continue;
            }
            if (!applyOperator(op, e.getValue(), value)) return false;
        }
        return true;
    }

    private static Object readJsonPath(Object value, String path) {
        if (value == null || path == null || path.trim().isEmpty()) {
            return null;
        }
        try {
            return JsonPath.parse(JsonUtils.write(value)).read(path);
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean applyOperator(String op, Object expected, Object actual) {
        String actStr = actual == null ? null : String.valueOf(actual);
        String expStr = expected == null ? null : String.valueOf(expected);
        switch (op) {
            case "equalTo":
                return scalarEquals(expected, actual);
            case "equalToIgnoringCase":
                return actStr != null && actStr.equalsIgnoreCase(expStr);
            case "matches":
                if (actStr == null) return false;
                try {
                    return Pattern.compile(expStr).matcher(actStr).matches();
                } catch (Exception e) {
                    return false;
                }
            case "contains":
                return actStr != null && actStr.contains(expStr);
            case "doesNotContain":
                return actStr == null || !actStr.contains(expStr);
            case "doesNotMatch":
                if (actStr == null) return true;
                try {
                    return !Pattern.compile(expStr).matcher(actStr).matches();
                } catch (Exception e) {
                    return true;
                }
            case "greaterThan":
                return compareNum(actual, expected) > 0;
            case "lessThan":
                return compareNum(actual, expected) < 0;
            case "before":
            case "after":
                return compareDate(actual, expected, "after".equals(op));
            default:
                return false;
        }
    }

    private static int compareNum(Object actual, Object expected) {
        try {
            return new BigDecimal(String.valueOf(actual)).compareTo(new BigDecimal(String.valueOf(expected)));
        } catch (Exception e) {
            return -1;
        }
    }

    private static boolean compareDate(Object actual, Object expected, boolean strictAfter) {
        try {
            ZonedDateTime a = parseDate(String.valueOf(actual));
            ZonedDateTime e = parseDate(String.valueOf(expected));
            if (a == null || e == null) return false;
            return strictAfter ? a.isAfter(e) : a.isBefore(e);
        } catch (Exception ex) {
            return false;
        }
    }

    private static ZonedDateTime parseDate(String s) {
        if (s == null || s.isEmpty()) return null;
        try {
            if (s.endsWith("Z")) return ZonedDateTime.parse(s);
            return ZonedDateTime.parse(s + "Z");
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean scalarEquals(Object expected, Object actual) {
        if (actual == null) {
            return false;
        }
        if (expected instanceof Number && actual instanceof Number) {
            return new BigDecimal(expected.toString()).compareTo(new BigDecimal(actual.toString())) == 0;
        }
        if (expected instanceof Boolean || actual instanceof Boolean) {
            return String.valueOf(expected).equalsIgnoreCase(String.valueOf(actual));
        }
        return String.valueOf(expected).equals(String.valueOf(actual));
    }

    /**
     * Determines whether a value is "blank" (ignored during matching).
     */
    public static boolean isBlankValue(Object v) {
        if (v == null) {
            return true;
        }
        if (v instanceof String) {
            return ((String) v).isEmpty();
        }
        if (v instanceof Collection<?>) {
            return ((Collection<?>) v).isEmpty();
        }
        if (v instanceof Map<?, ?>) {
            return ((Map<?, ?>) v).isEmpty();
        }
        return false;
    }

    /**
     * Recursively prunes blank fields and sorts by key, producing the normalized structure for canonical comparison.
     */
    @SuppressWarnings("unchecked")
    private static Object prune(Object value) {
        if (value instanceof Map<?, ?>) {
            Map<?, ?> map = (Map<?, ?>) value;
            TreeMap<String, Object> result = new TreeMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                Object pruned = prune(entry.getValue());
                if (!isBlankValue(pruned)) {
                    result.put(String.valueOf(entry.getKey()), pruned);
                }
            }
            return result;
        }
        if (value instanceof Collection<?>) {
            Collection<?> collection = (Collection<?>) value;
            List<Object> result = new ArrayList<>();
            for (Object item : collection) {
                result.add(prune(item));
            }
            return result;
        }
        return value;
    }

    /** Test seam: pure unit tests run without the Spring container and inject the mapper explicitly. */
    public static void setMapperForTesting(ObjectMapper objectMapper) {
        canonicalMapper = objectMapper;
    }
}
