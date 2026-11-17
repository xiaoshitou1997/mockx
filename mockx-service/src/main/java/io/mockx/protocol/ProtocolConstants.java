package io.mockx.protocol;

/**
 * 协议层共用的常量，消除各 handler 中散落的魔法字符串。
 */
public final class ProtocolConstants {

    private ProtocolConstants() {
    }

    // ── HTTP/WebSocket/SSE 请求 payload key ──
    public static final String METHOD = "method";
    public static final String PATH = "path";
    public static final String ROUTE = "route";
    public static final String QUERY_PARAMS = "query_params";
    public static final String HEADERS = "headers";
    public static final String BODY = "body";
    public static final String PATH_VARIABLES = "path_variables";
    public static final String CLIENT_IP = "client_ip";
    public static final String RAW_PATH = "raw_path";

    // ── HTTP 方法 ──
    public static final String METHOD_GET = "GET";
    public static final String METHOD_POST = "POST";
    public static final String METHOD_PUT = "PUT";
    public static final String METHOD_DELETE = "DELETE";

    // ── 响应 payload key ──
    public static final String STATUS_CODE = "status_code";
    public static final String PAYLOAD = "payload";
    public static final String BROADCAST = "broadcast";
    public static final String BINARY_BASE64 = "binary_base64";
    public static final String EVENTS = "events";
    public static final String EVENT = "event";
    public static final String DATA = "data";
    public static final String FRAMES = "frames";

    // ── SNMP ──
    public static final String OID = "oid";
    public static final String PDU_TYPE = "pdu_type";
    public static final String COMMUNITY = "community";
    public static final String VERSION = "version";
    public static final String VALUE = "value";
    public static final String ERROR_STATUS = "error_status";

    // ── Diameter ──
    public static final String SESSION_ID = "session_id";
    public static final String ORIGIN_HOST = "origin_host";
    public static final String ORIGIN_REALM = "origin_realm";
    public static final String AVPS = "avps";

    // ── SMPP ──
    public static final String COMMAND_ID = "command_id";
    public static final String COMMAND_STATUS = "command_status";
    public static final String SEQUENCE_NUMBER = "sequence_number";
    public static final String SYSTEM_ID = "system_id";
    public static final String SOURCE_ADDR = "source_addr";
    public static final String DESTINATION_ADDR = "destination_addr";
    public static final String SHORT_MESSAGE = "short_message";
    public static final String MESSAGE_ID = "message_id";
    public static final String TLVS = "tlvs";
    public static final String DELIVER_SM = "deliver_sm";

    // ── LDAP ──
    public static final String OPERATION = "operation";
    public static final String BASE_DN = "base_dn";
    public static final String FILTER = "filter";
    public static final String RESULT_CODE = "result_code";
    public static final String ENTRIES = "entries";
    public static final String ATTRIBUTES = "attributes";
    public static final String DN = "dn";

    // ── RADIUS ──
    public static final String CODE = "code";
    public static final String IDENTIFIER = "identifier";
    public static final String REPLY_MESSAGE = "reply_message";

    // ── HTTP Content-Type / Header ──
    public static final String CONTENT_TYPE_JSON = "application/json";
    public static final String CONTENT_TYPE_TEXT_EVENT_STREAM = "text/event-stream; charset=UTF-8";
    public static final String HEADER_AUTHORIZATION = "Authorization";
    public static final String HEADER_BEARER_PREFIX = "Bearer ";
    public static final String HEADER_CONTENT_TYPE = "Content-Type";
    public static final String HEADER_CACHE_CONTROL = "Cache-Control";
    public static final String HEADER_CONNECTION = "Connection";
    public static final String NO_CACHE = "no-cache";
    public static final String KEEP_ALIVE = "keep-alive";

    // ── Fault ──
    public static final String FAULT_PREFIX = "fault:";

    // ── 默认值 ──
    public static final int DEFAULT_HTTP_PORT = 8080;
    public static final int DEFAULT_CACHE_TTL_SECONDS = 3600;
    public static final String DEFAULT_HOST = "0.0.0.0";
    public static final String LOCALHOST = "127.0.0.1";
}
