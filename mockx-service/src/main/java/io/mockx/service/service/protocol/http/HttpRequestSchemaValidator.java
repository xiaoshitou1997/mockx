package io.mockx.service.service.protocol.http;

import org.springframework.util.CollectionUtils;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;


public final class HttpRequestSchemaValidator {

    private HttpRequestSchemaValidator() {
    }

    public static String validate(Map<String, Object> schema, Map<String, Object> requestPayload) {
        if (schema == null || !hasFieldDefinitions(schema)) {
            return null;
        }
        String error = validateFields(asList(schema.get("queryParams")), asMap(requestPayload.get("query_params")), "query parameter");
        if (error != null) {
            return error;
        }
        error = validateHeaders(asList(schema.get("headers")), asMap(requestPayload.get("headers")));
        if (error != null) {
            return error;
        }
        Map<String, Object> body = asMap(schema.get("body"));
        return body == null ? null : validateField(body, requestPayload.get("body"), "body");
    }

    private static boolean hasFieldDefinitions(Map<String, Object> schema) {
        return schema.get("queryParams") instanceof List || schema.get("headers") instanceof List
                || schema.get("body") instanceof Map;
    }

    private static String validateHeaders(List<?> fields, Map<String, Object> values) {
        if (fields == null) {
            return null;
        }
        for (Object item : fields) {
            Map<String, Object> field = asMap(item);
            if (field == null) {
                continue;
            }
            String name = string(field.get("name"));
            Object value = lookupIgnoreCase(values, name);
            String error = validateField(field, value, "header '" + name + "'");
            if (error != null) {
                return error;
            }
        }
        return null;
    }

    private static String validateFields(List<?> fields, Map<String, Object> values, String location) {
        if (fields == null) {
            return null;
        }
        for (Object item : fields) {
            Map<String, Object> field = asMap(item);
            if (field == null) {
                continue;
            }
            String name = string(field.get("name"));
            String error = validateField(field, values == null ? null : values.get(name), location + " '" + name + "'");
            if (error != null) {
                return error;
            }
        }
        return null;
    }

    private static String validateField(Map<String, Object> field, Object value, String location) {
        if (value == null) {
            return Boolean.TRUE.equals(field.get("required")) ? location + " is required" : null;
        }
        String type = string(field.get("type"));
        if (type.length() == 0) {
            type = "string";
        }
        BigDecimal number = null;
        if ("integer".equals(type)) {
            if (!String.valueOf(value).matches("[+-]?\\d+")) {
                return location + " must be an integer";
            }
            number = new BigDecimal(String.valueOf(value));
        } else if ("number".equals(type)) {
            try {
                number = new BigDecimal(String.valueOf(value));
            } catch (NumberFormatException e) {
                return location + " must be a number";
            }
        } else if ("boolean".equals(type)) {
            String text = String.valueOf(value);
            if (!"true".equalsIgnoreCase(text) && !"false".equalsIgnoreCase(text)) {
                return location + " must be a boolean";
            }
        } else if ("object".equals(type) && !(value instanceof Map)) {
            return location + " must be an object";
        } else if ("array".equals(type) && !(value instanceof Collection) && !value.getClass().isArray()) {
            return location + " must be an array";
        } else if ("string".equals(type) && !(value instanceof String)) {
            return location + " must be a string";
        }
        if (number != null) {
            String error = validateRange(field, number, location);
            if (error != null) {
                return error;
            }
        }
        if (value instanceof String) {
            String error = validateString(field, (String) value, location);
            if (error != null) {
                return error;
            }
        }
        List<?> enumValues = asList(field.get("enumValues"));
        if (!CollectionUtils.isEmpty(enumValues) && !contains(enumValues, value)) {
            return location + " must be one of " + enumValues;
        }
        if ("object".equals(type)) {
            return validateFields(asList(field.get("properties")), asMap(value), location);
        }
        return null;
    }

    private static String validateRange(Map<String, Object> field, BigDecimal value, String location) {
        BigDecimal minimum = decimal(field.get("minimum"));
        if (minimum != null && value.compareTo(minimum) < 0) {
            return location + " must be at least " + minimum;
        }
        BigDecimal maximum = decimal(field.get("maximum"));
        return maximum != null && value.compareTo(maximum) > 0 ? location + " must be at most " + maximum : null;
    }

    private static String validateString(Map<String, Object> field, String value, String location) {
        BigDecimal minLength = decimal(field.get("minLength"));
        if (minLength != null && value.length() < minLength.intValue()) {
            return location + " must have at least " + minLength + " characters";
        }
        BigDecimal maxLength = decimal(field.get("maxLength"));
        if (maxLength != null && value.length() > maxLength.intValue()) {
            return location + " must have at most " + maxLength + " characters";
        }
        String pattern = string(field.get("pattern"));
        if (pattern.length() > 0) {
            try {
                if (!Pattern.compile(pattern).matcher(value).matches()) {
                    return location + " does not match the required pattern";
                }
            } catch (PatternSyntaxException e) {
                return location + " has an invalid schema pattern";
            }
        }
        return null;
    }

    private static boolean contains(List<?> values, Object value) {
        for (Object candidate : values) {
            if (String.valueOf(candidate).equals(String.valueOf(value))) {
                return true;
            }
        }
        return false;
    }

    private static Object lookupIgnoreCase(Map<String, Object> values, String name) {
        if (values == null) {
            return null;
        }
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(name)) {
                return entry.getValue();
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        return value instanceof Map ? (Map<String, Object>) value : null;
    }

    private static List<?> asList(Object value) {
        return value instanceof List ? (List<?>) value : null;
    }

    private static BigDecimal decimal(Object value) {
        try {
            return value == null ? null : new BigDecimal(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String string(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
