package io.mockx.protocol.radius;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public final class RadiusConstants {

    public static final int MAX_PACKET_LENGTH = 4096;
    public static final int HEADER_LENGTH = 20;
    /** RFC 2865: shared secret 最长 16 字节没有上限,这里按常见实践限制。 */
    public static final int MAX_SECRET_LENGTH = 128;

    // Packet codes (RFC 2865/2866)
    public static final int ACCESS_REQUEST = 1;
    public static final int ACCESS_ACCEPT = 2;
    public static final int ACCESS_REJECT = 3;
    public static final int ACCOUNTING_REQUEST = 4;
    public static final int ACCOUNTING_RESPONSE = 5;
    public static final int ACCESS_CHALLENGE = 11;
    public static final int STATUS_SERVER = 12;
    public static final int STATUS_CLIENT = 13;
    public static final int DISCONNECT_REQUEST = 40;
    public static final int DISCONNECT_ACK = 41;
    public static final int DISCONNECT_NAK = 42;
    public static final int COA_REQUEST = 43;
    public static final int COA_ACK = 44;
    public static final int COA_NAK = 45;

    // 常用属性类型 (RFC 2865/2866/2868)
    public static final int ATTR_USER_NAME = 1;
    public static final int ATTR_USER_PASSWORD = 2;
    public static final int ATTR_CHAP_PASSWORD = 3;
    public static final int ATTR_NAS_IP = 4;
    public static final int ATTR_NAS_PORT = 5;
    public static final int ATTR_SERVICE_TYPE = 6;
    public static final int ATTR_FRAMED_IP = 8;
    public static final int ATTR_FRAMED_MTU = 12;
    public static final int ATTR_REPLY_MESSAGE = 18;
    public static final int ATTR_STATE = 24;
    public static final int ATTR_CLASS = 25;
    public static final int ATTR_VENDOR_SPECIFIC = 26;
    public static final int ATTR_SESSION_TIMEOUT = 27;
    public static final int ATTR_IDLE_TIMEOUT = 28;
    public static final int ATTR_TERMINATION_ACTION = 29;
    public static final int ATTR_CALLED_STATION_ID = 30;
    public static final int ATTR_CALLING_STATION_ID = 31;
    public static final int ATTR_NAS_IDENTIFIER = 32;
    public static final int ATTR_ACCT_STATUS_TYPE = 40;
    public static final int ATTR_ACCT_INPUT_OCTETS = 42;
    public static final int ATTR_ACCT_OUTPUT_OCTETS = 43;
    public static final int ATTR_ACCT_SESSION_ID = 44;
    public static final int ATTR_ACCT_DELAY_TIME = 41;
    public static final int ATTR_NAS_PORT_TYPE = 61;

    private static final Map<Integer, String> CODE_NAMES;
    private static final Map<String, Integer> CODE_VALUES;

    static {
        Map<Integer, String> names = new HashMap<>();
        names.put(ACCESS_REQUEST, "Access-Request");
        names.put(ACCESS_ACCEPT, "Access-Accept");
        names.put(ACCESS_REJECT, "Access-Reject");
        names.put(ACCOUNTING_REQUEST, "Accounting-Request");
        names.put(ACCOUNTING_RESPONSE, "Accounting-Response");
        names.put(ACCESS_CHALLENGE, "Access-Challenge");
        names.put(STATUS_SERVER, "Status-Server");
        names.put(STATUS_CLIENT, "Status-Client");
        names.put(DISCONNECT_REQUEST, "Disconnect-Request");
        names.put(DISCONNECT_ACK, "Disconnect-ACK");
        names.put(DISCONNECT_NAK, "Disconnect-NAK");
        names.put(COA_REQUEST, "CoA-Request");
        names.put(COA_ACK, "CoA-ACK");
        names.put(COA_NAK, "CoA-NAK");
        CODE_NAMES = Collections.unmodifiableMap(names);

        Map<String, Integer> values = new HashMap<>();
        for (Map.Entry<Integer, String> entry : names.entrySet()) {
            values.put(entry.getValue(), entry.getKey());
        }
        CODE_VALUES = Collections.unmodifiableMap(values);
    }

    private static final Map<Integer, String> ATTR_NAMES;
    private static final Map<String, Integer> ATTR_VALUES;

    static {
        Map<Integer, String> names = new HashMap<>();
        names.put(ATTR_USER_NAME, "User-Name");
        names.put(ATTR_USER_PASSWORD, "User-Password");
        names.put(ATTR_CHAP_PASSWORD, "CHAP-Password");
        names.put(ATTR_NAS_IP, "NAS-IP-Address");
        names.put(ATTR_NAS_PORT, "NAS-Port");
        names.put(ATTR_SERVICE_TYPE, "Service-Type");
        names.put(ATTR_FRAMED_IP, "Framed-IP-Address");
        names.put(ATTR_FRAMED_MTU, "Framed-MTU");
        names.put(ATTR_REPLY_MESSAGE, "Reply-Message");
        names.put(ATTR_STATE, "State");
        names.put(ATTR_CLASS, "Class");
        names.put(ATTR_VENDOR_SPECIFIC, "Vendor-Specific");
        names.put(ATTR_SESSION_TIMEOUT, "Session-Timeout");
        names.put(ATTR_IDLE_TIMEOUT, "Idle-Timeout");
        names.put(ATTR_TERMINATION_ACTION, "Termination-Action");
        names.put(ATTR_CALLED_STATION_ID, "Called-Station-Id");
        names.put(ATTR_CALLING_STATION_ID, "Calling-Station-Id");
        names.put(ATTR_NAS_IDENTIFIER, "NAS-Identifier");
        names.put(ATTR_ACCT_STATUS_TYPE, "Acct-Status-Type");
        names.put(ATTR_ACCT_INPUT_OCTETS, "Acct-Input-Octets");
        names.put(ATTR_ACCT_OUTPUT_OCTETS, "Acct-Output-Octets");
        names.put(ATTR_ACCT_SESSION_ID, "Acct-Session-Id");
        names.put(ATTR_ACCT_DELAY_TIME, "Acct-Delay-Time");
        names.put(ATTR_NAS_PORT_TYPE, "NAS-Port-Type");
        ATTR_NAMES = Collections.unmodifiableMap(names);

        Map<String, Integer> values = new HashMap<>();
        for (Map.Entry<Integer, String> entry : names.entrySet()) {
            values.put(entry.getValue(), entry.getKey());
        }
        ATTR_VALUES = Collections.unmodifiableMap(values);
    }

    private RadiusConstants() {
    }

    public static String codeName(int code) {
        return CODE_NAMES.get(code);
    }

    public static boolean isKnownCode(int code) {
        return CODE_NAMES.containsKey(code);
    }

    public static int codeValue(String name) {
        Integer value = name == null ? null : CODE_VALUES.get(name);
        return value == null ? -1 : value;
    }

    public static String attrName(int type) {
        String name = ATTR_NAMES.get(type);
        return name == null ? "Attr-" + type : name;
    }

    public static int attrType(String name) {
        Integer value = name == null ? null : ATTR_VALUES.get(name);
        return value == null ? -1 : value;
    }
}
