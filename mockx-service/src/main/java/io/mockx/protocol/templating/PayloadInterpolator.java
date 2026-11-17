package io.mockx.protocol.templating;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import org.apache.commons.lang3.StringUtils;
import io.mockx.util.JsonUtils;
import com.jayway.jsonpath.JsonPath;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 声明式响应模板：对 Scene 的 responsePayload 做 ${...} 插值（WireMock Handlebars 的精简版）。
 * <p>
 * 支持的表达式（语法 ${name args} 或 ${path.to.x}）：
 * <ul>
 *   <li>{@code ${request.method}} / {@code ${request.path}} / {@code ${request.path.[0]}} / {@code ${request.path.id}}（路径变量）</li>
 *   <li>{@code ${request.query.search}} / {@code ${request.headers.x-request-id}} / {@code ${request.body.name}}</li>
 *   <li>{@code ${now}} / {@code ${now offset='3 days' format='yyyy-MM-dd'}}</li>
 *   <li>{@code ${randomValue length=10 type='ALPHANUMERIC'}}、{@code ${uuid}}、{@code ${randomInt lower=1 upper=100}}</li>
 * </ul>
 * 仅对 SCENE 模式生效；SCRIPT 模式脚本自己生成响应，不走插值。
 * <p>
 * 设计取舍：不引入完整 Handlebars（避免新依赖 + 过度复杂），只覆盖 80% 常用场景。
 */
public final class PayloadInterpolator {

    private static final Pattern EXPR = Pattern.compile("\\$\\{([^}]+)}");
    private static final String ALPHANUMERIC = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    private static final String ALPHABETIC = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final String NUMERIC = "0123456789";
    private static final String HEX = "0123456789abcdef";

    private PayloadInterpolator() {
    }

    /**
     * 递归对 Map/List/String 做插值，返回新对象（不修改入参）。
     */
    @SuppressWarnings("unchecked")
    public static Object interpolate(Object value, Map<String, Object> requestPayload) {
        if (value instanceof Map<?, ?>) {
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : ((Map<?, ?>) value).entrySet()) {
                result.put(String.valueOf(e.getKey()), interpolate(e.getValue(), requestPayload));
            }
            return result;
        }
        if (value instanceof List<?>) {
            List<Object> result = new ArrayList<>();
            for (Object item : (List<?>) value) result.add(interpolate(item, requestPayload));
            return result;
        }
        if (value instanceof String) {
            return interpolateString((String) value, requestPayload);
        }
        return value;
    }

    public static Map<String, Object> interpolatePayload(Map<String, Object> responsePayload, Map<String, Object> requestPayload) {
        if (responsePayload == null) return null;
        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) interpolate(responsePayload, requestPayload);
        return result;
    }

    private static String interpolateString(String text, Map<String, Object> requestPayload) {
        if (text.indexOf('$') < 0 || text.indexOf('{') < 0) return text;
        Matcher m = EXPR.matcher(text);
        StringBuffer sb = new StringBuffer();
        boolean changed = false;
        while (m.find()) {
            String expr = m.group(1).trim();
            String replacement = evalExpression(expr, requestPayload);
            if (replacement != null) {
                m.appendReplacement(sb, Matcher.quoteReplacement(replacement));
                changed = true;
            } else {
                m.appendReplacement(sb, Matcher.quoteReplacement(m.group(0)));
            }
        }
        m.appendTail(sb);
        return changed ? sb.toString() : text;
    }

    private static String evalExpression(String expr, Map<String, Object> requestPayload) {
        // 简单词法：name 后跟可选 key='value' 参数
        String[] parts = splitExpr(expr);
        String head = parts[0];
        Map<String, String> args = parseArgs(parts);
        if (head.startsWith("request.")) {
            return str(requestPath(head.substring("request.".length()), requestPayload));
        }
        if ("jsonPath".equals(head)) {
            return str(jsonPath(args, requestPayload));
        }
        if ("now".equals(head)) {
            return now(args);
        }
        if ("uuid".equals(head)) {
            return UUID.randomUUID().toString();
        }
        if ("randomValue".equals(head)) {
            return randomValue(args);
        }
        if ("randomInt".equals(head)) {
            int lower = Integer.parseInt(args.getOrDefault("lower", "0"));
            int upper = Integer.parseInt(args.getOrDefault("upper", String.valueOf(Integer.MAX_VALUE)));
            return String.valueOf(ThreadLocalRandom.current().nextInt(lower, upper + 1));
        }
        return null;
    }

    private static Object jsonPath(Map<String, String> args, Map<String, Object> requestPayload) {
        String path = args.get("path");
        String source = args.getOrDefault("source", "body");
        Object value = requestPath(source, requestPayload);
        if (path == null || value == null) {
            return null;
        }
        try {
            return JsonPath.parse(JsonUtils.write(value)).read(path);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * request.xxx 路径解析，支持 path.[0] / path.id（路径变量）/ query.search / headers.x-foo / body.field。
     */
    private static Object requestPath(String path, Map<String, Object> requestPayload) {
        String[] segs = path.split("\\.");
        Object current = requestPayload;
        boolean first = true;
        for (String raw : segs) {
            if (current == null) return null;
            // [n] 形式
            Matcher arr = Pattern.compile("^\\[(\\d+)]$").matcher(raw);
            if (arr.matches()) {
                int idx = Integer.parseInt(arr.group(1));
                current = index(current, idx);
                first = false;
                continue;
            }
            // 第一段如果是 request 的根字段（method/path/query_params/headers/body/path_variables 等）
            if (first) {
                first = false;
                if ("path".equals(raw)) {
                    // 取出路径字符串；后续段（.id / [n]）基于它解析
                    current = requestPayload.get("path");
                    continue;
                }
                if ("query".equals(raw)) {
                    // query 是 query_params 的别名（WireMock 风格）
                    current = requestPayload.get("query_params");
                    continue;
                }
                Object v = ((Map<?, ?>) requestPayload).get(raw);
                current = v;
                continue;
            }
            if (current instanceof Map) {
                Object v = ((Map<?, ?>) current).get(raw);
                // path 变量兜底：如果 current 是 path 后续段，去 path_variables 取
                if (v == null) {
                    Object pv = requestPayload.get("path_variables");
                    if (pv instanceof Map) {
                        v = ((Map<?, ?>) pv).get(raw);
                    }
                }
                current = v;
            } else if (current instanceof String) {
                // path 字符串后的变量名 → 视为 path_variables 字段（WireMock 行为）
                Object pv = requestPayload.get("path_variables");
                current = pv instanceof Map ? ((Map<?, ?>) pv).get(raw) : null;
            } else {
                return null;
            }
        }
        return current;
    }

    private static Object index(Object value, int idx) {
        if (value instanceof List<?>) {
            List<?> list = (List<?>) value;
            return idx >= 0 && idx < list.size() ? list.get(idx) : null;
        }
        if (value instanceof String) {
            String s = (String) value;
            // path 按 / 分段
            String[] segs = s.split("/");
            // segs[0] 是空（开头 /），所以 idx 0 对应 segs[1]
            int real = idx + 1;
            return real >= 0 && real < segs.length ? segs[real] : null;
        }
        return null;
    }

    private static String now(Map<String, String> args) {
        ZonedDateTime now = ZonedDateTime.now();
        String offset = args.get("offset");
        if (offset != null) {
            now = applyOffset(now, offset);
        }
        String format = args.get("format");
        if (StringUtils.isBlank(format)) {
            return DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(now);
        }
        if ("epoch".equals(format)) {
            return String.valueOf(now.toInstant().toEpochMilli());
        }
        if ("unix".equals(format)) {
            return String.valueOf(now.toInstant().getEpochSecond());
        }
        try {
            return DateTimeFormatter.ofPattern(format).format(now);
        } catch (Exception e) {
            return DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(now);
        }
    }

    private static ZonedDateTime applyOffset(ZonedDateTime t, String offset) {
        // 形如 "3 days" / "-24 seconds" / "1 years"
        String[] parts = offset.trim().split("\\s+");
        if (parts.length < 2) return t;
        try {
            long amount = Long.parseLong(parts[0]);
            String unit = parts[1].toLowerCase();
            switch (unit) {
                case "year":
                case "years":
                    return t.plusYears(amount);
                case "month":
                case "months":
                    return t.plusMonths(amount);
                case "day":
                case "days":
                    return t.plusDays(amount);
                case "hour":
                case "hours":
                    return t.plusHours(amount);
                case "minute":
                case "minutes":
                    return t.plusMinutes(amount);
                case "second":
                case "seconds":
                    return t.plusSeconds(amount);
                default:
                    return t;
            }
        } catch (Exception e) {
            return t;
        }
    }

    private static String randomValue(Map<String, String> args) {
        String type = args.getOrDefault("type", "ALPHANUMERIC");
        int length = Integer.parseInt(args.getOrDefault("length", "36"));
        boolean upper = Boolean.parseBoolean(args.getOrDefault("uppercase", "false"));
        if ("UUID".equalsIgnoreCase(type)) {
            return UUID.randomUUID().toString();
        }
        String alphabet;
        switch (type.toUpperCase()) {
            case "ALPHABETIC":
                alphabet = ALPHABETIC;
                break;
            case "NUMERIC":
                alphabet = NUMERIC;
                break;
            case "HEXADECIMAL":
                alphabet = HEX;
                break;
            default:
                alphabet = ALPHANUMERIC;
        }
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(alphabet.charAt(ThreadLocalRandom.current().nextInt(alphabet.length())));
        }
        return upper ? sb.toString().toUpperCase() : sb.toString();
    }

    private static String[] splitExpr(String expr) {
        // 按 whitespace 分割，但保留引号内内容
        List<String> tokens = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        char quote = 0;
        for (int i = 0; i < expr.length(); i++) {
            char c = expr.charAt(i);
            if (quote != 0) {
                cur.append(c);
                if (c == quote) quote = 0;
                continue;
            }
            if (c == '\'' || c == '"') {
                quote = c;
                cur.append(c);
                continue;
            }
            if (Character.isWhitespace(c)) {
                if (cur.length() > 0) {
                    tokens.add(cur.toString());
                    cur.setLength(0);
                }
                continue;
            }
            cur.append(c);
        }
        if (cur.length() > 0) tokens.add(cur.toString());
        return tokens.toArray(new String[0]);
    }

    private static Map<String, String> parseArgs(String[] tokens) {
        if (tokens.length <= 1) return Collections.emptyMap();
        Map<String, String> args = new LinkedHashMap<>();
        for (int i = 1; i < tokens.length; i++) {
            String t = tokens[i];
            int eq = t.indexOf('=');
            if (eq > 0) {
                String k = t.substring(0, eq);
                String v = t.substring(eq + 1);
                if (v.length() >= 2 && (v.charAt(0) == '\'' || v.charAt(0) == '"') && v.charAt(v.length() - 1) == v.charAt(0)) {
                    v = v.substring(1, v.length() - 1);
                }
                args.put(k, v);
            }
        }
        return args;
    }

    private static String str(Object v) {
        if (v == null) return null;
        if (v instanceof String) return (String) v;
        return JsonUtils.write(v);
    }
}
