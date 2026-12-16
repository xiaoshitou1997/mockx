package io.mockx.service.service.protocol.templating;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import org.apache.commons.lang3.StringUtils;
import io.mockx.common.util.JsonUtils;
import com.jayway.jsonpath.InvalidPathException;
import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.PathNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;


public final class PayloadInterpolator {

    private static final Logger log = LoggerFactory.getLogger(PayloadInterpolator.class);

    private static final Pattern EXPR = Pattern.compile("\\$\\{([^}]+)}");
    private static final String ALPHANUMERIC = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    private static final String ALPHABETIC = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final String NUMERIC = "0123456789";
    private static final String HEX = "0123456789abcdef";

    private PayloadInterpolator() {
    }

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
            for (Object item : (List<?>) value) {
                result.add(interpolate(item, requestPayload));
            }
            return result;
        }
        if (value instanceof String) {
            return interpolateString((String) value, requestPayload);
        }
        return value;
    }

    public static Map<String, Object> interpolatePayload(Map<String, Object> responsePayload, Map<String, Object> requestPayload) {
        if (responsePayload == null) {
            return null;
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) interpolate(responsePayload, requestPayload);
        return result;
    }

    private static String interpolateString(String text, Map<String, Object> requestPayload) {
        if (text.indexOf('$') < 0 || text.indexOf('{') < 0) {
            return text;
        }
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
        } catch (PathNotFoundException e) {
            log.debug("Template jsonPath matched no value: path={}", path);
            return null;
        } catch (InvalidPathException e) {
            log.warn("Template jsonPath is invalid: path={}", path);
            throw new IllegalStateException("Template jsonPath is invalid: " + path, e);
        } catch (Exception e) {
            log.warn("Template jsonPath could not be evaluated: path={}, cause={}", path, e.getClass().getSimpleName());
            throw new IllegalStateException("Template jsonPath could not be evaluated: " + path, e);
        }
    }

    private static Object requestPath(String path, Map<String, Object> requestPayload) {
        String[] segs = path.split("\\.");
        Object current = requestPayload;
        boolean first = true;
        for (String raw : segs) {
            if (current == null) {
                return null;
            }
            Matcher arr = Pattern.compile("^\\[(\\d+)]$").matcher(raw);
            if (arr.matches()) {
                int idx = Integer.parseInt(arr.group(1));
                current = index(current, idx);
                first = false;
                continue;
            }
            if (first) {
                first = false;
                if ("path".equals(raw)) {
                    current = requestPayload.get("path");
                    continue;
                }
                if ("query".equals(raw)) {
                    current = requestPayload.get("query_params");
                    continue;
                }
                Object v = ((Map<?, ?>) requestPayload).get(raw);
                current = v;
                continue;
            }
            if (current instanceof Map) {
                Object v = ((Map<?, ?>) current).get(raw);
                if (v == null) {
                    Object pv = requestPayload.get("path_variables");
                    if (pv instanceof Map) {
                        v = ((Map<?, ?>) pv).get(raw);
                    }
                }
                current = v;
            } else if (current instanceof String) {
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
            String[] segs = s.split("/");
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
        } catch (IllegalArgumentException e) {
            log.warn("Template date format is invalid: format={}", format);
            throw new IllegalStateException("Template date format is invalid: " + format, e);
        }
    }

    private static ZonedDateTime applyOffset(ZonedDateTime t, String offset) {
        String[] parts = offset.trim().split("\\s+");
        if (parts.length < 2) {
            log.warn("Template date offset is malformed: offset={}", offset);
            throw new IllegalStateException("Template date offset is malformed: " + offset);
        }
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
                    log.warn("Template date offset unit is unknown: offset={}", offset);
                    throw new IllegalStateException("Template date offset unit is unknown: " + offset);
            }
        } catch (NumberFormatException e) {
            log.warn("Template date offset amount is not a number: offset={}", offset);
            throw new IllegalStateException("Template date offset amount is not a number: " + offset, e);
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
        List<String> tokens = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        char quote = 0;
        for (int i = 0; i < expr.length(); i++) {
            char c = expr.charAt(i);
            if (quote != 0) {
                cur.append(c);
                if (c == quote) {
                    quote = 0;
                }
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
        if (cur.length() > 0) {
            tokens.add(cur.toString());
        }
        return tokens.toArray(new String[0]);
    }

    private static Map<String, String> parseArgs(String[] tokens) {
        if (tokens.length <= 1) {
            return Collections.emptyMap();
        }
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
        if (v == null) {
            return null;
        }
        if (v instanceof String) {
            return (String) v;
        }
        return JsonUtils.write(v);
    }
}
