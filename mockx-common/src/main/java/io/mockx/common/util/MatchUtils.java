package io.mockx.common.util;

import java.util.ArrayList;
import java.time.ZonedDateTime;
import tools.jackson.databind.json.JsonMapper;
import com.jayway.jsonpath.InvalidPathException;
import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.PathNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import static io.mockx.common.util.JsonUtils.defaultMapper;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

@Component
public class MatchUtils {

    private static final Logger log = LoggerFactory.getLogger(MatchUtils.class);

    private static volatile JsonMapper canonicalMapper = defaultMapper();

    public MatchUtils(JsonMapper jsonMapper) {
        MatchUtils.canonicalMapper = jsonMapper;
    }

    private static final Set<String> OPERATORS = new HashSet<>(Arrays.asList(
            "equalTo", "equalToIgnoringCase", "matches", "contains", "doesNotContain",
            "doesNotMatch", "absent", "greaterThan", "lessThan", "before", "after", "jsonPath"
    ));

    public static String canonicalCondition(Map<String, Object> condition) {
        try {
            Object pruned = prune(condition);
            Object root = pruned == null ? new TreeMap<String, Object>() : pruned;
            return canonicalMapper.writeValueAsString(root);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to compute condition canonical form", e);
        }
    }

    public static boolean matches(Object expected, Object actual) {
        if (isBlankValue(expected)) {
            return true;
        }
        if (expected instanceof Map<?, ?>) {
            return matchesMap((Map<?, ?>) expected, actual);
        }
        if (expected instanceof Collection<?>) {
            return matchesCollection((Collection<?>) expected, actual);
        }
        return scalarEquals(expected, actual);
    }

    private static boolean matchesMap(Map<?, ?> expected, Object actual) {
        if (isOperatorMap(expected)) {
            return applyOperators(expected, actual);
        }
        if (!(actual instanceof Map<?, ?>)) {
            return false;
        }
        Map<?, ?> actualMap = (Map<?, ?>) actual;
        for (Map.Entry<?, ?> entry : expected.entrySet()) {
            if (isBlankValue(entry.getValue())) {
                continue;
            }
            if (!matches(entry.getValue(), actualMap.get(entry.getKey()))) {
                return false;
            }
        }
        return true;
    }

    private static boolean matchesCollection(Collection<?> expected, Object actual) {
        if (!(actual instanceof Collection<?>)) {
            return false;
        }
        Collection<?> actualList = (Collection<?>) actual;
        for (Object expItem : expected) {
            if (!containsMatch(expItem, actualList)) {
                return false;
            }
        }
        return true;
    }

    private static boolean containsMatch(Object expected, Collection<?> actual) {
        for (Object actItem : actual) {
            if (matches(expected, actItem)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isOperatorMap(Map<?, ?> map) {
        if (map.isEmpty()) {
            return false;
        }
        for (Object k : map.keySet()) {
            if (!OPERATORS.contains(String.valueOf(k))) {
                return false;
            }
        }
        return true;
    }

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
            if (!applyOperator(op, e.getValue(), value)) {
                return false;
            }
        }
        return true;
    }

    private static Object readJsonPath(Object value, String path) {
        if (value == null || path == null || path.trim().isEmpty()) {
            return null;
        }
        try {
            return JsonPath.parse(JsonUtils.write(value)).read(path);
        } catch (PathNotFoundException e) {
            log.debug("Scene condition jsonPath matched no value: path={}", path);
            return null;
        } catch (InvalidPathException e) {
            log.warn("Scene condition jsonPath is invalid: path={}", path);
            throw new IllegalStateException("Scene condition jsonPath is invalid: " + path, e);
        } catch (Exception e) {
            log.warn("Scene condition jsonPath could not be evaluated: path={}, cause={}", path, e.getClass().getSimpleName());
            throw new IllegalStateException("Scene condition jsonPath could not be evaluated: " + path, e);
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
                return matchesPattern(expStr, actStr);
            case "contains":
                return actStr != null && actStr.contains(expStr);
            case "doesNotContain":
                return actStr == null || !actStr.contains(expStr);
            case "doesNotMatch":
                return actStr == null || !matchesPattern(expStr, actStr);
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

    private static boolean matchesPattern(String pattern, String value) {
        if (value == null) {
            return false;
        }
        try {
            return Pattern.compile(pattern).matcher(value).matches();
        } catch (Exception e) {
            log.warn("Scene condition regex is invalid: pattern={}, cause={}", pattern, e.getClass().getSimpleName());
            throw new IllegalStateException("Scene condition regex is invalid: " + pattern, e);
        }
    }

    private static int compareNum(Object actual, Object expected) {
        if (actual == null || expected == null) {
            throw new IllegalStateException("Scene condition numeric comparison has a missing value");
        }
        try {
            return new BigDecimal(String.valueOf(actual)).compareTo(new BigDecimal(String.valueOf(expected)));
        } catch (Exception e) {
            log.warn("Scene condition numeric comparison failed: actual={}, expected={}", actual, expected);
            throw new IllegalStateException("Scene condition numeric comparison failed", e);
        }
    }

    private static boolean compareDate(Object actual, Object expected, boolean strictAfter) {
        if (actual == null || expected == null) {
            return false;
        }
        ZonedDateTime a = parseDate(String.valueOf(actual));
        ZonedDateTime e = parseDate(String.valueOf(expected));
        if (a == null || e == null) {
            log.warn("Scene condition date comparison failed: actual={}, expected={}", actual, expected);
            throw new IllegalStateException("Scene condition date comparison failed");
        }
        return strictAfter ? a.isAfter(e) : a.isBefore(e);
    }

    private static ZonedDateTime parseDate(String s) {
        if (s == null || s.isEmpty()) {
            return null;
        }
        try {
            if (s.endsWith("Z")) {
                return ZonedDateTime.parse(s);
            }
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

    public static void setMapperForTesting(JsonMapper jsonMapper) {
        canonicalMapper = jsonMapper;
    }
}
