package io.mockx.service.service.protocol.radius;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import io.mockx.service.service.protocol.radius.RadiusAttribute;

import io.mockx.service.service.protocol.radius.RadiusProtocol;

public final class RadiusAttributes {

    private RadiusAttributes() {
    }

    public static List<RadiusAttribute> fromPayload(Map<String, Object> payload) {
        List<RadiusAttribute> attributes = new ArrayList<>();
        if (payload == null) {
            return attributes;
        }
        Object replyMessage = payload.get("reply_message");
        if (replyMessage != null) {
            attributes.add(new RadiusAttribute(RadiusProtocol.ATTR_REPLY_MESSAGE,
                    String.valueOf(replyMessage).getBytes(StandardCharsets.UTF_8)));
        }
        Object framedIp = payload.get("framed_ip_address");
        if (framedIp != null) {
            attributes.add(new RadiusAttribute(RadiusProtocol.ATTR_FRAMED_IP,
                    ipBytes(String.valueOf(framedIp))));
        }
        Object sessionTimeout = payload.get("session_timeout");
        if (sessionTimeout instanceof Number) {
            attributes.add(new RadiusAttribute(RadiusProtocol.ATTR_SESSION_TIMEOUT,
                    intBytes(((Number) sessionTimeout).intValue())));
        }
        Object idleTimeout = payload.get("idle_timeout");
        if (idleTimeout instanceof Number) {
            attributes.add(new RadiusAttribute(RadiusProtocol.ATTR_IDLE_TIMEOUT,
                    intBytes(((Number) idleTimeout).intValue())));
        }
        Object serviceType = payload.get("service_type");
        if (serviceType instanceof Number) {
            attributes.add(new RadiusAttribute(RadiusProtocol.ATTR_SERVICE_TYPE,
                    intBytes(((Number) serviceType).intValue())));
        }
        Object className = payload.get("class");
        if (className != null) {
            attributes.add(new RadiusAttribute(RadiusProtocol.ATTR_CLASS,
                    String.valueOf(className).getBytes(StandardCharsets.UTF_8)));
        }
        Object state = payload.get("state");
        if (state != null) {
            attributes.add(new RadiusAttribute(RadiusProtocol.ATTR_STATE,
                    String.valueOf(state).getBytes(StandardCharsets.UTF_8)));
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> extra = (Map<String, Object>) payload.get("attributes");
        if (extra != null) {
            for (Map.Entry<String, Object> entry : extra.entrySet()) {
                int type = resolveType(entry.getKey());
                if (type > 0) {
                    attributes.add(new RadiusAttribute(type,
                            String.valueOf(entry.getValue()).getBytes(StandardCharsets.UTF_8)));
                }
            }
        }
        return attributes;
    }

    private static int resolveType(String key) {
        if (key == null) {
            return -1;
        }
        int named = RadiusProtocol.attrType(key);
        if (named > 0) {
            return named;
        }
        if (key.startsWith("attr-")) {
            try {
                return Integer.parseInt(key.substring(5));
            } catch (NumberFormatException ignored) {
                return -1;
            }
        }
        try {
            return Integer.parseInt(key);
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    private static byte[] ipBytes(String ip) {
        String[] parts = ip.split("\\.");
        byte[] bytes = new byte[4];
        for (int i = 0; i < 4; i++) {
            int octet = i < parts.length ? Integer.parseInt(parts[i].trim()) : 0;
            bytes[i] = (byte) (octet & 0xFF);
        }
        return bytes;
    }

    private static byte[] intBytes(int value) {
        return new byte[]{
                (byte) (value >> 24), (byte) (value >> 16), (byte) (value >> 8), (byte) value};
    }
}
