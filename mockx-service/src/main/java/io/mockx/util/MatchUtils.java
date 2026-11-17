package io.mockx.util;

import java.util.ArrayList;
import java.time.ZonedDateTime;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.jayway.jsonpath.JsonPath;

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
 * Scene condition 求值：空值忽略、简单类型精确匹配、对象子集匹配、数组包含匹配，
 * 并支持 WireMock 风格的操作符（matches/contains/absent/doesNotContain/doesNotMatch/
 * greaterThan/lessThan/before/after 等）。
 */
public final class MatchUtils {

    private static final ObjectMapper CANONICAL = new ObjectMapper()
            .configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);

    /**
     * 已识别的操作符 key。condition 叶子节点的 Map 若 key 全部在此集合内，按操作符匹配。
     */
    private static final Set<String> OPERATORS = new HashSet<>(Arrays.asList(
            "equalTo", "equalToIgnoringCase", "matches", "contains", "doesNotContain",
            "doesNotMatch", "absent", "greaterThan", "lessThan", "before", "after", "jsonPath"
    ));

    private MatchUtils() {
    }

    /**
     * 归一化 condition 的 canonical 字符串，用于同 Endpoint 下 Scene 精确重复判重。
     * 递归按 key 排序、剔除空值，结构相同即返回相同字符串。
     */
    public static String canonicalCondition(Map<String, Object> condition) {
        try {
            Object pruned = prune(condition);
            Object root = pruned == null ? new TreeMap<String, Object>() : pruned;
            return CANONICAL.writeValueAsString(root);
        } catch (Exception e) {
            throw new IllegalStateException("计算 condition canonical 失败", e);
        }
    }

    /**
     * 判断实际请求是否满足匹配条件（子集匹配 + 操作符匹配）。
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
     * Map 的所有 key 都在已知操作符集合内 → 当操作符 Map 处理。
     */
    private static boolean isOperatorMap(Map<?, ?> map) {
        if (map.isEmpty()) return false;
        for (Object k : map.keySet()) {
            if (!OPERATORS.contains(String.valueOf(k))) return false;
        }
        return true;
    }

    /**
     * 对实际值应用操作符。
     */
    private static boolean applyOperators(Map<?, ?> ops, Object actual) {
        Object value = actual;
        if (ops.containsKey("jsonPath")) {
            value = readJsonPath(actual, String.valueOf(ops.get("jsonPath")));
            if (value == null) {
                return false;
            }
        }
        if (ops.containsKey("absent")) {
            boolean expectAbsent = Boolean.TRUE.equals(ops.get("absent"));
            return expectAbsent ? isBlankValue(value) : !isBlankValue(value);
        }
        for (Map.Entry<?, ?> e : ops.entrySet()) {
            String op = String.valueOf(e.getKey());
            if ("jsonPath".equals(op)) {
                continue;
            }
            Object expected = e.getValue();
            if (!applyOperator(op, expected, value)) return false;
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
     * 判断值是否为"空"（参与匹配时忽略）。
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
     * 递归剔除空字段、按 key 排序，得到用于 canonical 比对的归一化结构。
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
}
