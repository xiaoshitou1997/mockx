package io.mockx.protocol.diameter.codec;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * Encoding and decoding of DIAMETER messages and AVPs (RFC 6733 binary format).
 */
public final class DiameterCodec {

    private static final Logger log = LoggerFactory.getLogger(DiameterCodec.class);

    private DiameterCodec() {
    }

    public static DiameterMessage decode(ByteBuf in) {
        DiameterMessage message = new DiameterMessage();
        message.setVersion(in.readUnsignedByte());
        int length = readInt3(in);
        message.setFlags(in.readUnsignedByte());
        message.setCommandCode(readInt3(in));
        message.setApplicationId(in.readUnsignedInt());
        message.setHopByHopId(in.readUnsignedInt());
        message.setEndToEndId(in.readUnsignedInt());
        int remaining = length - 20;
        decodeAvps(in, remaining, message.getAvps(), message.getUnknownAvps());
        return message;
    }

    private static void decodeAvps(ByteBuf in, int totalBytes, Map<String, Object> target,
                                   List<String> unknown) {
        int end = in.readerIndex() + totalBytes;
        while (in.readerIndex() + 8 <= end && in.readableBytes() >= 8) {
            long code = in.readUnsignedInt();
            int flags = in.readUnsignedByte();
            int avpLen = readInt3(in);
            long vendorId = 0;
            int headerLen = 8;
            if ((flags & DiameterConstants.AVP_FLAG_VENDOR) != 0) {
                vendorId = in.readUnsignedInt();
                headerLen = 12;
            }
            int dataLen = avpLen - headerLen;
            if (dataLen < 0 || in.readableBytes() < dataLen) {
                break;
            }
            byte[] data = new byte[dataLen];
            in.readBytes(data);
            int pad = (4 - (avpLen % 4)) % 4;
            in.skipBytes(Math.min(pad, in.readableBytes()));

            AvpDictionary.Def def = AvpDictionary.byCode((int) code, vendorId);
            if (def == null) {
                unknown.add("AVP-" + code);
                target.put("AVP-" + code, toHex(data));
            } else {
                target.put(def.name(), decodeValue(def.type(), data));
            }
        }
    }

    private static Object decodeValue(AvpType type, byte[] data) {
        switch (type) {
            case UNSIGNED32:
            case ENUMERATED:
            case TIME:
                return readUnsigned(data, 4);
            case INTEGER32:
                return (int) readUnsigned(data, 4);
            case UNSIGNED64:
                return readUnsigned(data, 8);
            case UTF8STRING:
            case IDENTITY:
                return new String(data, StandardCharsets.UTF_8);
            case OCTETSTRING:
                return new String(data, StandardCharsets.UTF_8);
            case ADDRESS:
                return decodeAddress(data);
            case GROUPED: {
                Map<String, Object> nested = new LinkedHashMap<>();
                ByteBuf buf = Unpooled.wrappedBuffer(data);
                try {
                    decodeAvps(buf, data.length, nested, new ArrayList<>());
                } finally {
                    buf.release();
                }
                return nested;
            }
            default:
                throw new IllegalArgumentException("Unknown AvpType: " + type);
        }
    }

    public static ByteBuf encode(DiameterMessage message) {
        ByteBuf avpBuf = Unpooled.buffer();
        for (Map.Entry<String, Object> entry : message.getAvps().entrySet()) {
            encodeAvp(avpBuf, entry.getKey(), entry.getValue());
        }
        int length = 20 + avpBuf.readableBytes();
        ByteBuf out = Unpooled.buffer(length);
        out.writeByte(message.getVersion());
        writeInt3(out, length);
        out.writeByte(message.getFlags());
        writeInt3(out, message.getCommandCode());
        out.writeInt((int) message.getApplicationId());
        out.writeInt((int) message.getHopByHopId());
        out.writeInt((int) message.getEndToEndId());
        out.writeBytes(avpBuf);
        avpBuf.release();
        return out;
    }

    @SuppressWarnings("unchecked")
    private static void encodeAvp(ByteBuf out, String name, Object value) {
        AvpDictionary.Def def = AvpDictionary.byName(name);
        if (def == null) {
            // AVP not in the dictionary: supports explicit declaration as Map{code, vendor_id?, type, value} / {avps:...}
            if (value instanceof Map<?, ?>) {
                Map<String, Object> declared = tryDeclaredAvp((Map<?, ?>) value);
                if (declared != null) {
                    encodeDeclaredAvp(out, declared);
                    return;
                }
            }
            log.warn("AVP name not registered in DIAMETER response, ignored: {}", name);
            return;
        }
        ByteBuf data = Unpooled.buffer();
        try {
            if (def.type() == AvpType.GROUPED && value instanceof Map<?, ?>) {
                Map<?, ?> map = (Map<?, ?>) value;
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    encodeAvp(data, String.valueOf(entry.getKey()), entry.getValue());
                }
            } else {
                encodeValue(data, def.type(), value);
            }
            int flags = DiameterConstants.AVP_FLAG_MANDATORY;
            int headerLen = 8;
            if (def.vendorId() != 0) {
                flags |= DiameterConstants.AVP_FLAG_VENDOR;
                headerLen = 12;
            }
            int avpLen = headerLen + data.readableBytes();
            out.writeInt(def.code());
            out.writeByte(flags);
            writeInt3(out, avpLen);
            if (def.vendorId() != 0) {
                out.writeInt((int) def.vendorId());
            }
            out.writeBytes(data);
            int pad = (4 - (avpLen % 4)) % 4;
            for (int i = 0; i < pad; i++) {
                out.writeByte(0);
            }
        } finally {
            data.release();
        }
    }

    /**
     * Explicit declaration form for AVPs not in the dictionary:
     * {"code":9999,"vendor_id":?,"type":"OCTETSTRING","value":...}.
     * Binary values can use value_base64 / value_hex; Grouped AVPs can use avps: {...} or avps: [{...}].
     */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> tryDeclaredAvp(Map<?, ?> map) {
        Object codeObj = map.get("code");
        Object typeObj = map.get("type");
        if (codeObj == null || typeObj == null) {
            return null;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        long code;
        if (codeObj instanceof Number) {
            code = ((Number) codeObj).longValue();
        } else {
            try {
                code = Long.parseLong(String.valueOf(codeObj).trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        result.put("code", code);
        AvpType type;
        try {
            type = AvpType.valueOf(String.valueOf(typeObj).trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
        result.put("type", type);
        Object vendorObj = map.containsKey("vendor_id") ? map.get("vendor_id") : map.get("vendorId");
        long vendorId = 0L;
        if (vendorObj instanceof Number) {
            vendorId = ((Number) vendorObj).longValue();
        } else if (vendorObj != null) {
            try {
                vendorId = Long.parseLong(String.valueOf(vendorObj).trim());
            } catch (NumberFormatException ignored) {
            }
        }
        result.put("vendor_id", vendorId);
        result.put("value", map.get("value"));
        result.put("value_base64", map.get("value_base64"));
        result.put("value_hex", map.get("value_hex"));
        result.put("mandatory", map.get("mandatory"));
        result.put("protected", map.get("protected"));
        if (map.get("avps") instanceof Map<?, ?> || map.get("avps") instanceof List<?>) {
            result.put("avps", map.get("avps"));
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private static void encodeDeclaredAvp(ByteBuf out, Map<String, Object> declared) {
        long code = (Long) declared.get("code");
        AvpType type = (AvpType) declared.get("type");
        long vendorId = declared.get("vendor_id") == null ? 0L
                : ((Number) declared.get("vendor_id")).longValue();
        ByteBuf data = Unpooled.buffer();
        try {
            if (type == AvpType.GROUPED) {
                Object avps = declared.get("avps");
                if (avps instanceof Map<?, ?>) {
                    Map<?, ?> map = (Map<?, ?>) avps;
                    for (Map.Entry<?, ?> entry : map.entrySet()) {
                        encodeAvp(data, String.valueOf(entry.getKey()), entry.getValue());
                    }
                } else if (avps instanceof List<?>) {
                    for (Object item : (List<?>) avps) {
                        if (item instanceof Map<?, ?>) {
                            Map<String, Object> child = tryDeclaredAvp((Map<?, ?>) item);
                            if (child != null) {
                                encodeDeclaredAvp(data, child);
                            }
                        }
                    }
                }
            } else {
                encodeDeclaredValue(data, type, declared);
            }
            int flags = bool(declared.get("mandatory"), true) ? DiameterConstants.AVP_FLAG_MANDATORY : 0;
            if (bool(declared.get("protected"), false)) {
                flags |= 0x20;
            }
            int headerLen = 8;
            if (vendorId != 0) {
                flags |= DiameterConstants.AVP_FLAG_VENDOR;
                headerLen = 12;
            }
            int avpLen = headerLen + data.readableBytes();
            out.writeInt((int) code);
            out.writeByte(flags);
            writeInt3(out, avpLen);
            if (vendorId != 0) {
                out.writeInt((int) vendorId);
            }
            out.writeBytes(data);
            int pad = (4 - (avpLen % 4)) % 4;
            for (int i = 0; i < pad; i++) {
                out.writeByte(0);
            }
        } finally {
            data.release();
        }
    }

    private static void encodeDeclaredValue(ByteBuf data, AvpType type, Map<String, Object> declared) {
        Object base64 = declared.get("value_base64");
        if (base64 != null) {
            data.writeBytes(Base64.getDecoder().decode(String.valueOf(base64)));
            return;
        }
        Object hex = declared.get("value_hex");
        if (hex != null) {
            data.writeBytes(fromHex(String.valueOf(hex)));
            return;
        }
        encodeValue(data, type, declared.get("value"));
    }

    private static void encodeValue(ByteBuf data, AvpType type, Object value) {
        switch (type) {
            case UNSIGNED32:
            case ENUMERATED:
            case TIME:
            case INTEGER32:
                data.writeInt((int) toLong(value));
                break;
            case UNSIGNED64:
                data.writeLong(toLong(value));
                break;
            case UTF8STRING:
            case IDENTITY:
            case OCTETSTRING:
                data.writeBytes(String.valueOf(value).getBytes(StandardCharsets.UTF_8));
                break;
            case ADDRESS:
                encodeAddress(data, String.valueOf(value));
                break;
            case GROUPED:
                // Already handled in encodeAvp; falls through to empty here
                break;
        }
    }

    private static long toLong(Object value) {
        if (value instanceof Number) {
            Number n = (Number) value;
            return n.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private static boolean bool(Object value, boolean defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        return Boolean.parseBoolean(String.valueOf(value));
    }

    private static long readUnsigned(byte[] data, int len) {
        long v = 0;
        int n = Math.min(len, data.length);
        for (int i = 0; i < n; i++) {
            v = (v << 8) | (data[i] & 0xFF);
        }
        return v;
    }

    private static String decodeAddress(byte[] data) {
        if (data.length >= 6 && ((data[0] << 8 | (data[1] & 0xFF)) & 0xFFFF) == 1) {
            return (data[2] & 0xFF) + "." + (data[3] & 0xFF) + "." + (data[4] & 0xFF) + "." + (data[5] & 0xFF);
        }
        return toHex(data);
    }

    private static void encodeAddress(ByteBuf data, String ip) {
        String[] parts = ip.split("\\.");
        if (parts.length == 4) {
            data.writeShort(1);
            for (String part : parts) {
                data.writeByte(Integer.parseInt(part.trim()) & 0xFF);
            }
        } else {
            data.writeShort(1);
            data.writeBytes(new byte[]{0, 0, 0, 0});
        }
    }

    private static int readInt3(ByteBuf in) {
        return (in.readUnsignedByte() << 16) | (in.readUnsignedByte() << 8) | in.readUnsignedByte();
    }

    private static void writeInt3(ByteBuf out, int value) {
        out.writeByte((value >> 16) & 0xFF);
        out.writeByte((value >> 8) & 0xFF);
        out.writeByte(value & 0xFF);
    }

    private static String toHex(byte[] data) {
        StringBuilder sb = new StringBuilder(data.length * 2);
        for (byte b : data) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }

    private static byte[] fromHex(String value) {
        String normalized = value.replace(" ", "").replace(":", "").trim();
        if ((normalized.length() & 1) == 1) {
            normalized = "0" + normalized;
        }
        byte[] data = new byte[normalized.length() / 2];
        for (int i = 0; i < data.length; i++) {
            int hi = Character.digit(normalized.charAt(i * 2), 16);
            int lo = Character.digit(normalized.charAt(i * 2 + 1), 16);
            if (hi < 0 || lo < 0) {
                throw new IllegalArgumentException("Invalid hex value: " + value);
            }
            data[i] = (byte) ((hi << 4) | lo);
        }
        return data;
    }
}
