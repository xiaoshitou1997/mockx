package io.mockx.service.service.protocol.smpp;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import io.mockx.service.service.protocol.smpp.SmppPdu;
import io.mockx.service.service.protocol.smpp.SmppProtocol;

public final class SmppMessageCodec {

    private static final Logger log = LoggerFactory.getLogger(SmppMessageCodec.class);

    private static final Charset GSM_COMPATIBLE_CHARSET = StandardCharsets.ISO_8859_1;

    private SmppMessageCodec() {
    }

    public static Map<String, Object> decode(SmppPdu pdu) {
        Map<String, Object> fields = new LinkedHashMap<>();
        String commandName = SmppProtocol.commandName(pdu.getCommandId());
        fields.put("command_id", commandName == null ? unsignedHex(pdu.getCommandId()) : commandName);
        fields.put("command_status", pdu.getCommandStatus());
        fields.put("sequence_number", pdu.getSequenceNumber());
        fields.put("is_response", SmppProtocol.isResponse(pdu.getCommandId()));
        ByteBuf body = Unpooled.wrappedBuffer(pdu.getBody() == null ? new byte[0] : pdu.getBody());
        try {
            int commandId = pdu.getCommandId() & 0x7FFFFFFF;
            if (SmppProtocol.isResponse(pdu.getCommandId())) {
                decodeResponseBody(commandId, body, fields);
            } else if (SmppProtocol.isBind(commandId)) {
                decodeBind(body, fields);
            } else if (commandId == SmppProtocol.SUBMIT_SM || commandId == SmppProtocol.DELIVER_SM) {
                decodeSubmitOrDeliver(body, fields);
            } else if (commandId == SmppProtocol.QUERY_SM) {
                decodeQuery(body, fields);
            } else if (commandId == SmppProtocol.CANCEL_SM) {
                decodeCancel(body, fields);
            } else if (commandId == SmppProtocol.REPLACE_SM) {
                decodeReplace(body, fields);
            } else if (commandId == SmppProtocol.DATA_SM) {
                decodeDataSm(body, fields);
            }
            if (body.isReadable()) {
                fields.put("tlvs", readTlvs(body));
            }
            return fields;
        } finally {
            body.release();
        }
    }

    public static byte[] responseBody(int requestCommandId, Map<String, Object> response, Map<String, Object> request) {
        ByteBuf body = Unpooled.buffer();
        try {
            int commandId = requestCommandId & 0x7FFFFFFF;
            if (SmppProtocol.isBind(commandId)) {
                int status = SmppProtocol.status(response.get("command_status"), SmppProtocol.ESME_ROK);
                writeCString(body, text(response, "system_id", status == SmppProtocol.ESME_ROK ? "MockX" : ""));
            } else if (commandId == SmppProtocol.SUBMIT_SM || commandId == SmppProtocol.DELIVER_SM
                    || commandId == SmppProtocol.DATA_SM) {
                writeCString(body, text(response, "message_id", commandId == SmppProtocol.DELIVER_SM ? "" : newMessageId()));
            } else if (commandId == SmppProtocol.QUERY_SM) {
                writeCString(body, text(response, "message_id", text(request, "message_id", "")));
                writeCString(body, text(response, "final_date", ""));
                body.writeByte(number(response, "message_state", 2));
                body.writeByte(number(response, "error_code", 0));
            }
            writeTlvs(body, map(response.get("tlvs")));
            return bytes(body);
        } finally {
            body.release();
        }
    }

    public static byte[] deliverBody(Map<String, Object> fields) {
        ByteBuf body = Unpooled.buffer();
        try {
            writeCString(body, text(fields, "service_type", ""));
            body.writeByte(number(fields, "source_addr_ton", 0));
            body.writeByte(number(fields, "source_addr_npi", 0));
            writeCString(body, text(fields, "source_addr", "MockX"));
            body.writeByte(number(fields, "dest_addr_ton", 1));
            body.writeByte(number(fields, "dest_addr_npi", 1));
            writeCString(body, text(fields, "destination_addr", ""));
            body.writeByte(number(fields, "esm_class", 0));
            body.writeByte(number(fields, "protocol_id", 0));
            body.writeByte(number(fields, "priority_flag", 0));
            writeCString(body, text(fields, "schedule_delivery_time", ""));
            writeCString(body, text(fields, "validity_period", ""));
            body.writeByte(number(fields, "registered_delivery", 0));
            body.writeByte(number(fields, "replace_if_present_flag", 0));
            int dataCoding = number(fields, "data_coding", 0);
            body.writeByte(dataCoding);
            body.writeByte(number(fields, "sm_default_msg_id", 0));
            byte[] message = encodeMessage(text(fields, "short_message", ""), dataCoding);
            body.writeByte(Math.min(message.length, 254));
            body.writeBytes(message, 0, Math.min(message.length, 254));
            writeTlvs(body, map(fields.get("tlvs")));
            return bytes(body);
        } finally {
            body.release();
        }
    }

    private static void decodeBind(ByteBuf body, Map<String, Object> fields) {
        fields.put("system_id", readCString(body));
        fields.put("password", readCString(body));
        fields.put("system_type", readCString(body));
        fields.put("interface_version", readUnsignedByte(body));
        fields.put("addr_ton", readUnsignedByte(body));
        fields.put("addr_npi", readUnsignedByte(body));
        fields.put("address_range", readCString(body));
    }

    private static void decodeSubmitOrDeliver(ByteBuf body, Map<String, Object> fields) {
        fields.put("service_type", readCString(body));
        fields.put("source_addr_ton", readUnsignedByte(body));
        fields.put("source_addr_npi", readUnsignedByte(body));
        fields.put("source_addr", readCString(body));
        fields.put("dest_addr_ton", readUnsignedByte(body));
        fields.put("dest_addr_npi", readUnsignedByte(body));
        fields.put("destination_addr", readCString(body));
        fields.put("esm_class", readUnsignedByte(body));
        fields.put("protocol_id", readUnsignedByte(body));
        fields.put("priority_flag", readUnsignedByte(body));
        fields.put("schedule_delivery_time", readCString(body));
        fields.put("validity_period", readCString(body));
        fields.put("registered_delivery", readUnsignedByte(body));
        fields.put("replace_if_present_flag", readUnsignedByte(body));
        int dataCoding = readUnsignedByte(body);
        fields.put("data_coding", dataCoding);
        fields.put("sm_default_msg_id", readUnsignedByte(body));
        int length = readUnsignedByte(body);
        byte[] message = readBytes(body, length);
        fields.put("short_message", decodeMessage(message, dataCoding));
    }

    private static void decodeQuery(ByteBuf body, Map<String, Object> fields) {
        fields.put("message_id", readCString(body));
        fields.put("source_addr_ton", readUnsignedByte(body));
        fields.put("source_addr_npi", readUnsignedByte(body));
        fields.put("source_addr", readCString(body));
    }

    private static void decodeCancel(ByteBuf body, Map<String, Object> fields) {
        fields.put("service_type", readCString(body));
        fields.put("message_id", readCString(body));
        fields.put("source_addr_ton", readUnsignedByte(body));
        fields.put("source_addr_npi", readUnsignedByte(body));
        fields.put("source_addr", readCString(body));
        fields.put("dest_addr_ton", readUnsignedByte(body));
        fields.put("dest_addr_npi", readUnsignedByte(body));
        fields.put("destination_addr", readCString(body));
    }

    private static void decodeReplace(ByteBuf body, Map<String, Object> fields) {
        fields.put("message_id", readCString(body));
        fields.put("source_addr_ton", readUnsignedByte(body));
        fields.put("source_addr_npi", readUnsignedByte(body));
        fields.put("source_addr", readCString(body));
        fields.put("schedule_delivery_time", readCString(body));
        fields.put("validity_period", readCString(body));
        fields.put("registered_delivery", readUnsignedByte(body));
        fields.put("sm_default_msg_id", readUnsignedByte(body));
        fields.put("short_message", decodeMessage(readBytes(body, readUnsignedByte(body)), 0));
    }

    private static void decodeDataSm(ByteBuf body, Map<String, Object> fields) {
        fields.put("service_type", readCString(body));
        fields.put("source_addr_ton", readUnsignedByte(body));
        fields.put("source_addr_npi", readUnsignedByte(body));
        fields.put("source_addr", readCString(body));
        fields.put("dest_addr_ton", readUnsignedByte(body));
        fields.put("dest_addr_npi", readUnsignedByte(body));
        fields.put("destination_addr", readCString(body));
        fields.put("esm_class", readUnsignedByte(body));
        fields.put("registered_delivery", readUnsignedByte(body));
        fields.put("data_coding", readUnsignedByte(body));
    }

    private static void decodeResponseBody(int commandId, ByteBuf body, Map<String, Object> fields) {
        if (!body.isReadable()) {
            return;
        }
        if (SmppProtocol.isBind(commandId)) {
            fields.put("system_id", readCString(body));
        } else if (commandId == SmppProtocol.SUBMIT_SM || commandId == SmppProtocol.DELIVER_SM
                || commandId == SmppProtocol.DATA_SM) {
            fields.put("message_id", readCString(body));
        } else if (commandId == SmppProtocol.QUERY_SM) {
            fields.put("message_id", readCString(body));
            fields.put("final_date", readCString(body));
            fields.put("message_state", readUnsignedByte(body));
            fields.put("error_code", readUnsignedByte(body));
        }
    }

    private static Map<String, Object> readTlvs(ByteBuf body) {
        Map<String, Object> tlvs = new LinkedHashMap<>();
        while (body.readableBytes() >= 4) {
            int tag = body.readUnsignedShort();
            int length = body.readUnsignedShort();
            byte[] value = readBytes(body, length);
            String decoded = new String(value, StandardCharsets.UTF_8);
            tlvs.put(String.format("0x%04X", tag), decoded);
            if (tag == SmppProtocol.TLV_MESSAGE_PAYLOAD) {
                tlvs.put("message_payload", decoded);
            } else if (tag == SmppProtocol.TLV_RECEIPTED_MESSAGE_ID) {
                tlvs.put("receipted_message_id", trimNull(decoded));
            } else if (tag == SmppProtocol.TLV_MESSAGE_STATE && value.length > 0) {
                tlvs.put("message_state", value[0] & 0xFF);
            }
        }
        return tlvs;
    }

    private static void writeTlvs(ByteBuf body, Map<String, Object> tlvs) {
        for (Map.Entry<String, Object> entry : tlvs.entrySet()) {
            int tag = tlvTag(entry.getKey());
            if (tag < 0) {
                continue;
            }
            byte[] value = entry.getValue() instanceof Number && tag == SmppProtocol.TLV_MESSAGE_STATE
                    ? new byte[]{((Number) entry.getValue()).byteValue()}
                    : String.valueOf(entry.getValue()).getBytes(StandardCharsets.UTF_8);
            body.writeShort(tag);
            body.writeShort(value.length);
            body.writeBytes(value);
        }
    }

    private static int tlvTag(String key) {
        if ("message_payload".equals(key)) {
            return SmppProtocol.TLV_MESSAGE_PAYLOAD;
        }
        if ("receipted_message_id".equals(key)) {
            return SmppProtocol.TLV_RECEIPTED_MESSAGE_ID;
        }
        if ("message_state".equals(key)) {
            return SmppProtocol.TLV_MESSAGE_STATE;
        }
        try {
            return key.startsWith("0x") || key.startsWith("0X")
                    ? Integer.parseInt(key.substring(2), 16) : Integer.parseInt(key);
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    private static int readUnsignedByte(ByteBuf body) {
        return body.isReadable() ? body.readUnsignedByte() : 0;
    }

    private static String readCString(ByteBuf body) {
        int start = body.readerIndex();
        while (body.isReadable()) {
            if (body.readByte() == 0) {
                int length = body.readerIndex() - start - 1;
                return body.toString(start, length, GSM_COMPATIBLE_CHARSET);
            }
        }
        return body.toString(start, body.readerIndex() - start, GSM_COMPATIBLE_CHARSET);
    }

    private static void writeCString(ByteBuf body, String value) {
        body.writeCharSequence(value == null ? "" : value, GSM_COMPATIBLE_CHARSET);
        body.writeByte(0);
    }

    private static byte[] readBytes(ByteBuf body, int requested) {
        int length = Math.min(Math.max(requested, 0), body.readableBytes());
        byte[] bytes = new byte[length];
        body.readBytes(bytes);
        return bytes;
    }

    private static byte[] bytes(ByteBuf body) {
        byte[] bytes = new byte[body.readableBytes()];
        body.getBytes(body.readerIndex(), bytes);
        return bytes;
    }

    private static byte[] encodeMessage(String value, int dataCoding) {
        return value.getBytes(dataCoding == 8 ? StandardCharsets.UTF_16BE : GSM_COMPATIBLE_CHARSET);
    }

    private static String decodeMessage(byte[] value, int dataCoding) {
        return new String(value, dataCoding == 8 ? StandardCharsets.UTF_16BE : GSM_COMPATIBLE_CHARSET);
    }

    private static String text(Map<String, Object> values, String key, String defaultValue) {
        Object value = values == null ? null : values.get(key);
        return value == null ? defaultValue : String.valueOf(value);
    }

    private static int number(Map<String, Object> values, String key, int defaultValue) {
        Object value = values == null ? null : values.get(key);
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        if (value == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException e) {
            log.warn("SMPP numeric field could not be parsed: field={}, value={}", key, value);
            throw new IllegalArgumentException("SMPP numeric field could not be parsed: " + key, e);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object value) {
        return value instanceof Map ? (Map<String, Object>) value : new LinkedHashMap<String, Object>();
    }

    private static String unsignedHex(int value) {
        return String.format("0x%08X", value);
    }

    private static String newMessageId() {
        return Long.toHexString(System.currentTimeMillis()) + Long.toHexString(System.nanoTime());
    }

    private static String trimNull(String value) {
        int nullIndex = value.indexOf('\0');
        return nullIndex < 0 ? value : value.substring(0, nullIndex);
    }
}
