package io.mockx.protocol.radius;

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/**
 * RADIUS 报文编解码(RFC 2865)。
 * Code(1) + Identifier(1) + Length(2) + Authenticator(16) + Attributes...
 * 响应 Authenticator = MD5(Code+ID+Length+RequestAuth+Attributes+Secret)。
 */
public final class RadiusPacketCodec {

    private RadiusPacketCodec() {
    }

    /**
     * 解析 UDP 载荷;长度非法或截断抛 IllegalArgumentException。
     */
    public static RadiusPacket decode(byte[] data) {
        if (data == null || data.length < RadiusConstants.HEADER_LENGTH) {
            throw new IllegalArgumentException("RADIUS packet too short");
        }
        int length = ((data[2] & 0xFF) << 8) | (data[3] & 0xFF);
        if (length < RadiusConstants.HEADER_LENGTH || length > data.length
                || length > RadiusConstants.MAX_PACKET_LENGTH) {
            throw new IllegalArgumentException("Invalid RADIUS length: " + length);
        }
        RadiusPacket packet = new RadiusPacket();
        packet.setCode(data[0] & 0xFF);
        packet.setIdentifier(data[1] & 0xFF);
        byte[] authenticator = new byte[16];
        System.arraycopy(data, 4, authenticator, 0, 16);
        packet.setAuthenticator(authenticator);

        List<RadiusAttribute> attributes = new ArrayList<>();
        int position = RadiusConstants.HEADER_LENGTH;
        while (position < length) {
            int type = data[position] & 0xFF;
            int attrLength = data[position + 1] & 0xFF;
            if (attrLength < 2 || position + attrLength > length) {
                throw new IllegalArgumentException("Invalid attribute length: " + attrLength);
            }
            byte[] value = new byte[attrLength - 2];
            System.arraycopy(data, position + 2, value, 0, attrLength - 2);
            attributes.add(new RadiusAttribute(type, value));
            position += attrLength;
        }
        packet.setAttributes(attributes);
        return packet;
    }

    /**
     * 编码响应报文并计算 Response Authenticator。
     */
    public static byte[] encodeResponse(RadiusPacket response, byte[] requestAuthenticator, String secret) {
        byte[] body = encodeWithoutAuthenticator(response, requestAuthenticator);
        byte[] digest = md5(body, secret);
        byte[] out = new byte[body.length];
        System.arraycopy(body, 0, out, 0, body.length);
        System.arraycopy(digest, 0, out, 4, 16);
        return out;
    }

    /**
     * 编码时 Authenticator 占位用请求的值(计算 MD5 前的中间产物)。
     */
    private static byte[] encodeWithoutAuthenticator(RadiusPacket response, byte[] requestAuthenticator) {
        int attributesLength = 0;
        for (RadiusAttribute attribute : response.getAttributes()) {
            attributesLength += 2 + attribute.getValue().length;
        }
        int total = RadiusConstants.HEADER_LENGTH + attributesLength;
        if (total > RadiusConstants.MAX_PACKET_LENGTH) {
            throw new IllegalArgumentException("RADIUS response too large");
        }
        ByteBuffer buffer = ByteBuffer.allocate(total);
        buffer.put((byte) response.getCode());
        buffer.put((byte) response.getIdentifier());
        buffer.putShort((short) total);
        buffer.put(requestAuthenticator == null ? new byte[16] : requestAuthenticator);
        for (RadiusAttribute attribute : response.getAttributes()) {
            buffer.put((byte) attribute.getType());
            buffer.put((byte) (attribute.getValue().length + 2));
            buffer.put(attribute.getValue());
        }
        return buffer.array();
    }

    /**
     * Response Authenticator = MD5(Code+ID+Length+RequestAuth+Attributes+Secret)。
     */
    private static byte[] md5(byte[] body, String secret) {
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            digest.update(body);
            if (secret != null) {
                digest.update(secret.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            return digest.digest();
        } catch (Exception e) {
            throw new IllegalStateException("MD5 unavailable", e);
        }
    }
}
