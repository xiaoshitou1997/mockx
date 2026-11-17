package io.mockx.protocol.ldap;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public final class LdapConstants {

    public static final int MAX_MESSAGE_LENGTH = 1024 * 1024;

    // LDAP 操作 tag (RFC 4511)
    public static final int BIND_REQUEST = 0x60;
    public static final int BIND_RESPONSE = 0x61;
    public static final int UNBIND_REQUEST = 0x42;
    public static final int SEARCH_REQUEST = 0x63;
    public static final int SEARCH_RESULT_ENTRY = 0x64;
    public static final int SEARCH_RESULT_DONE = 0x65;
    public static final int MODIFY_REQUEST = 0x66;
    public static final int MODIFY_RESPONSE = 0x67;
    public static final int ADD_REQUEST = 0x68;
    public static final int ADD_RESPONSE = 0x69;
    public static final int DELETE_REQUEST = 0x4A;
    public static final int DELETE_RESPONSE = 0x6B;
    public static final int MODIFY_DN_REQUEST = 0x6C;
    public static final int MODIFY_DN_RESPONSE = 0x6D;
    public static final int COMPARE_REQUEST = 0x6E;
    public static final int COMPARE_RESPONSE = 0x6F;
    public static final int ABANDON_REQUEST = 0x50;
    public static final int EXTENDED_REQUEST = 0x77;
    public static final int EXTENDED_RESPONSE = 0x78;
    public static final int INTERMEDIATE_RESPONSE = 0x79;

    // Result codes (RFC 4511 附录 A)
    public static final int SUCCESS = 0;
    public static final int OPERATIONS_ERROR = 1;
    public static final int PROTOCOL_ERROR = 2;
    public static final int TIME_LIMIT_EXCEEDED = 3;
    public static final int SIZE_LIMIT_EXCEEDED = 4;
    public static final int COMPARE_FALSE = 5;
    public static final int COMPARE_TRUE = 6;
    public static final int AUTH_METHOD_NOT_SUPPORTED = 7;
    // 8 reserved (strongAuthRequired)
    // 9-10 reserved
    public static final int REFERRAL = 10;
    public static final int ADMIN_LIMIT_EXCEEDED = 11;
    public static final int UNAVAILABLE_CRITICAL_EXTENSION = 12;
    public static final int CONFIDENTIALITY_REQUIRED = 13;
    public static final int SASL_BIND_IN_PROGRESS = 14;
    public static final int NO_SUCH_ATTRIBUTE = 16;
    public static final int UNDEFINED_ATTRIBUTE_TYPE = 17;
    public static final int INAPPROPRIATE_MATCHING = 18;
    public static final int CONSTRAINT_VIOLATION = 19;
    public static final int ATTRIBUTE_OR_VALUE_EXISTS = 20;
    public static final int INVALID_ATTRIBUTE_SYNTAX = 21;
    public static final int NO_SUCH_OBJECT = 32;
    public static final int ALIAS_PROBLEM = 33;
    public static final int INVALID_DN_SYNTAX = 34;
    // 35 reserved (aliasDereferencingProblem)
    public static final int INAPPROPRIATE_AUTHENTICATION = 48;
    public static final int INVALID_CREDENTIALS = 49;
    public static final int INSUFFICIENT_ACCESS_RIGHTS = 50;
    public static final int BUSY = 51;
    public static final int UNAVAILABLE = 52;
    public static final int UNWILLING_TO_PERFORM = 53;
    public static final int LOOP_DETECT = 54;
    public static final int NAMING_VIOLATION = 64;
    public static final int OBJECT_CLASS_VIOLATION = 65;
    public static final int NOT_ALLOWED_ON_NONLEAF = 66;
    public static final int NOT_ALLOWED_ON_RDN = 67;
    public static final int ENTRY_ALREADY_EXISTS = 68;
    public static final int OBJECT_CLASS_MODS_PROHIBITED = 69;
    public static final int AFFECTS_MULTIPLE_DSAS = 71;
    public static final int OTHER = 80;

    // BER 标签
    public static final int BER_SEQUENCE = 0x30;
    public static final int BER_SET = 0x31;
    public static final int BER_OCTET_STRING = 0x04;
    public static final int BER_INTEGER = 0x02;
    public static final int BER_BOOLEAN = 0x01;
    public static final int BER_ENUMERATED = 0x0A;
    /** AuthenticationChoice.simple — context-specific primitive [0]。 */
    public static final int BER_SIMPLE_AUTH_TAG = 0x80;

    // Search scope (RFC 4511 4.5.1.2)
    public static final int SCOPE_BASE_OBJECT = 0;
    public static final int SCOPE_SINGLE_LEVEL = 1;
    public static final int SCOPE_WHOLE_SUBTREE = 2;

    private static final Map<Integer, String> OPERATION_NAMES;
    private static final Map<String, Integer> OPERATION_TAGS;
    private static final Map<Integer, String> RESULT_MESSAGES;
    private static final Map<String, Integer> RESULT_CODES;

    static {
        Map<Integer, String> names = new HashMap<>();
        names.put(BIND_REQUEST, "bind");
        names.put(UNBIND_REQUEST, "unbind");
        names.put(SEARCH_REQUEST, "search");
        names.put(MODIFY_REQUEST, "modify");
        names.put(ADD_REQUEST, "add");
        names.put(DELETE_REQUEST, "delete");
        names.put(MODIFY_DN_REQUEST, "modify_dn");
        names.put(COMPARE_REQUEST, "compare");
        names.put(ABANDON_REQUEST, "abandon");
        names.put(EXTENDED_REQUEST, "extended");
        OPERATION_NAMES = Collections.unmodifiableMap(names);

        Map<String, Integer> tags = new HashMap<>();
        for (Map.Entry<Integer, String> entry : names.entrySet()) {
            tags.put(entry.getValue(), entry.getKey());
        }
        OPERATION_TAGS = Collections.unmodifiableMap(tags);

        Map<Integer, String> messages = new HashMap<>();
        messages.put(SUCCESS, "success");
        messages.put(OPERATIONS_ERROR, "operationsError");
        messages.put(PROTOCOL_ERROR, "protocolError");
        messages.put(TIME_LIMIT_EXCEEDED, "timeLimitExceeded");
        messages.put(SIZE_LIMIT_EXCEEDED, "sizeLimitExceeded");
        messages.put(COMPARE_FALSE, "compareFalse");
        messages.put(COMPARE_TRUE, "compareTrue");
        messages.put(AUTH_METHOD_NOT_SUPPORTED, "authMethodNotSupported");
        messages.put(REFERRAL, "referral");
        messages.put(SASL_BIND_IN_PROGRESS, "saslBindInProgress");
        messages.put(NO_SUCH_ATTRIBUTE, "noSuchAttribute");
        messages.put(INVALID_ATTRIBUTE_SYNTAX, "invalidAttributeSyntax");
        messages.put(NO_SUCH_OBJECT, "noSuchObject");
        messages.put(INVALID_DN_SYNTAX, "invalidDNSyntax");
        messages.put(INAPPROPRIATE_AUTHENTICATION, "inappropriateAuthentication");
        messages.put(INVALID_CREDENTIALS, "invalidCredentials");
        messages.put(INSUFFICIENT_ACCESS_RIGHTS, "insufficientAccessRights");
        messages.put(BUSY, "busy");
        messages.put(UNAVAILABLE, "unavailable");
        messages.put(UNWILLING_TO_PERFORM, "unwillingToPerform");
        messages.put(LOOP_DETECT, "loopDetect");
        messages.put(NAMING_VIOLATION, "namingViolation");
        messages.put(OBJECT_CLASS_VIOLATION, "objectClassViolation");
        messages.put(NOT_ALLOWED_ON_NONLEAF, "notAllowedOnNonLeaf");
        messages.put(ENTRY_ALREADY_EXISTS, "entryAlreadyExists");
        messages.put(OBJECT_CLASS_MODS_PROHIBITED, "objectClassModsProhibited");
        messages.put(OTHER, "other");
        RESULT_MESSAGES = Collections.unmodifiableMap(messages);

        Map<String, Integer> codes = new HashMap<>();
        for (Map.Entry<Integer, String> entry : messages.entrySet()) {
            codes.put(entry.getValue(), entry.getKey());
        }
        RESULT_CODES = Collections.unmodifiableMap(codes);
    }

    private LdapConstants() {
    }

    public static String operationName(int protocolOpTag) {
        return OPERATION_NAMES.get(protocolOpTag);
    }

    public static boolean isKnownRequest(int protocolOpTag) {
        return OPERATION_NAMES.containsKey(protocolOpTag);
    }

    public static boolean isResponseTag(int protocolOpTag) {
        switch (protocolOpTag) {
            case BIND_RESPONSE:
            case SEARCH_RESULT_ENTRY:
            case SEARCH_RESULT_DONE:
            case MODIFY_RESPONSE:
            case ADD_RESPONSE:
            case DELETE_RESPONSE:
            case MODIFY_DN_RESPONSE:
            case COMPARE_RESPONSE:
            case EXTENDED_RESPONSE:
            case INTERMEDIATE_RESPONSE:
                return true;
            default:
                return false;
        }
    }

    public static int responseTag(int requestTag) {
        switch (requestTag) {
            case BIND_REQUEST: return BIND_RESPONSE;
            case SEARCH_REQUEST: return SEARCH_RESULT_DONE;
            case MODIFY_REQUEST: return MODIFY_RESPONSE;
            case ADD_REQUEST: return ADD_RESPONSE;
            case DELETE_REQUEST: return DELETE_RESPONSE;
            case MODIFY_DN_REQUEST: return MODIFY_DN_RESPONSE;
            case COMPARE_REQUEST: return COMPARE_RESPONSE;
            case EXTENDED_REQUEST: return EXTENDED_RESPONSE;
            default: return EXTENDED_RESPONSE;
        }
    }

    public static String resultMessage(int code) {
        String message = RESULT_MESSAGES.get(code);
        return message == null ? "other" : message;
    }

    public static int resultCode(Object value, int defaultValue) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        if (value == null) {
            return defaultValue;
        }
        String text = String.valueOf(value).trim();
        Integer named = RESULT_CODES.get(text);
        if (named != null) {
            return named;
        }
        try {
            return text.startsWith("0x") || text.startsWith("0X")
                    ? (int) Long.parseLong(text.substring(2), 16) : Integer.parseInt(text);
        } catch (NumberFormatException ignored) {
            return defaultValue;
        }
    }

    public static int operationTag(String operationName) {
        Integer value = operationName == null ? null : OPERATION_TAGS.get(operationName.toLowerCase());
        return value == null ? -1 : value;
    }
}
