package io.mockx.service.service.protocol.smpp;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


public final class SmppProtocol {

    private static final Logger log = LoggerFactory.getLogger(SmppProtocol.class);

    public static final int HEADER_LENGTH = 16;
    public static final int MAX_PDU_LENGTH = 1024 * 1024;

    public static final int BIND_RECEIVER = 0x00000001;
    public static final int BIND_TRANSMITTER = 0x00000002;
    public static final int QUERY_SM = 0x00000003;
    public static final int SUBMIT_SM = 0x00000004;
    public static final int DELIVER_SM = 0x00000005;
    public static final int UNBIND = 0x00000006;
    public static final int REPLACE_SM = 0x00000007;
    public static final int CANCEL_SM = 0x00000008;
    public static final int BIND_TRANSCEIVER = 0x00000009;
    public static final int ENQUIRE_LINK = 0x00000015;
    public static final int DATA_SM = 0x00000103;
    public static final int GENERIC_NACK = 0x80000000;

    public static final int ESME_ROK = 0x00000000;
    public static final int ESME_RINVMSGLEN = 0x00000001;
    public static final int ESME_RINVCMDID = 0x00000003;
    public static final int ESME_RINVBNDSTS = 0x00000004;
    public static final int ESME_RALYBND = 0x00000005;
    public static final int ESME_RBINDFAIL = 0x0000000D;
    public static final int ESME_RINVPASWD = 0x0000000E;
    public static final int ESME_RINVSYSID = 0x0000000F;
    public static final int ESME_RSYSERR = 0x00000008;
    public static final int ESME_RINVMSGID = 0x0000000C;

    public static final int TLV_MESSAGE_PAYLOAD = 0x0424;
    public static final int TLV_RECEIPTED_MESSAGE_ID = 0x001E;
    public static final int TLV_MESSAGE_STATE = 0x0427;
    public static final int TLV_SC_INTERFACE_VERSION = 0x0210;

    private static final Map<Integer, String> COMMAND_NAMES;
    private static final Map<String, Integer> COMMAND_IDS;
    private static final Map<String, Integer> STATUS_CODES;

    static {
        Map<Integer, String> names = new HashMap<>();
        names.put(BIND_RECEIVER, "bind_receiver");
        names.put(BIND_TRANSMITTER, "bind_transmitter");
        names.put(QUERY_SM, "query_sm");
        names.put(SUBMIT_SM, "submit_sm");
        names.put(DELIVER_SM, "deliver_sm");
        names.put(UNBIND, "unbind");
        names.put(REPLACE_SM, "replace_sm");
        names.put(CANCEL_SM, "cancel_sm");
        names.put(BIND_TRANSCEIVER, "bind_transceiver");
        names.put(ENQUIRE_LINK, "enquire_link");
        names.put(DATA_SM, "data_sm");
        COMMAND_NAMES = Collections.unmodifiableMap(names);

        Map<String, Integer> ids = new HashMap<>();
        for (Map.Entry<Integer, String> entry : names.entrySet()) {
            ids.put(entry.getValue(), entry.getKey());
        }
        COMMAND_IDS = Collections.unmodifiableMap(ids);

        Map<String, Integer> statuses = new HashMap<>();
        statuses.put("ESME_ROK", ESME_ROK);
        statuses.put("ESME_RINVMSGLEN", ESME_RINVMSGLEN);
        statuses.put("ESME_RINVCMDID", ESME_RINVCMDID);
        statuses.put("ESME_RINVBNDSTS", ESME_RINVBNDSTS);
        statuses.put("ESME_RALYBND", ESME_RALYBND);
        statuses.put("ESME_RBINDFAIL", ESME_RBINDFAIL);
        statuses.put("ESME_RINVPASWD", ESME_RINVPASWD);
        statuses.put("ESME_RINVSYSID", ESME_RINVSYSID);
        statuses.put("ESME_RSYSERR", ESME_RSYSERR);
        statuses.put("ESME_RINVMSGID", ESME_RINVMSGID);
        STATUS_CODES = Collections.unmodifiableMap(statuses);
    }

    private SmppProtocol() {
    }

    public static String commandName(int commandId) {
        return COMMAND_NAMES.get(commandId & 0x7FFFFFFF);
    }

    public static int commandId(String commandName) {
        Integer value = commandName == null ? null : COMMAND_IDS.get(commandName.toLowerCase(Locale.ROOT));
        return value == null ? -1 : value;
    }

    public static boolean isResponse(int commandId) {
        return (commandId & 0x80000000) != 0;
    }

    public static int responseId(int commandId) {
        return commandId | 0x80000000;
    }

    public static boolean isBind(int commandId) {
        return commandId == BIND_RECEIVER || commandId == BIND_TRANSMITTER || commandId == BIND_TRANSCEIVER;
    }

    public static int status(Object value, int defaultValue) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        if (value == null) {
            return defaultValue;
        }
        String text = String.valueOf(value).trim();
        Integer named = STATUS_CODES.get(text.toUpperCase());
        if (named != null) {
            return named;
        }
        try {
            return text.startsWith("0x") || text.startsWith("0X")
                    ? (int) Long.parseLong(text.substring(2), 16) : Integer.parseInt(text);
        } catch (NumberFormatException e) {
            log.warn("SMPP command status could not be parsed: status={}", text);
            throw new IllegalArgumentException("SMPP command status could not be parsed: " + text, e);
        }
    }
}
