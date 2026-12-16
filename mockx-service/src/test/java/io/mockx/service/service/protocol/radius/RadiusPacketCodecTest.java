package io.mockx.service.service.protocol.radius;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import io.mockx.service.service.protocol.radius.RadiusAttribute;
import io.mockx.service.service.protocol.radius.RadiusPacket;
import io.mockx.service.service.protocol.radius.RadiusPacketCodec;
import io.mockx.service.service.protocol.radius.RadiusProtocol;

class RadiusPacketCodecTest {

    @Test
    void decodeRejectsShortAndTruncated() {
        assertThatThrownBy(() -> RadiusPacketCodec.decode(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RadiusPacketCodec.decode(new byte[10])).isInstanceOf(IllegalArgumentException.class);
        byte[] badLength = new byte[20];
        badLength[2] = 0x0F;
        badLength[3] = 0x00;
        assertThatThrownBy(() -> RadiusPacketCodec.decode(badLength)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void decodeRejectsOversizedDeclaredLength() {
        byte[] data = new byte[24];
        data[2] = 0x10;
        data[3] = 0x01;
        assertThatThrownBy(() -> RadiusPacketCodec.decode(data)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void decodeRejectsBadAttributeLength() {
        byte[] data = new byte[23];
        data[2] = 0;
        data[3] = 23;
        data[20] = 1;
        data[21] = 0;
        assertThatThrownBy(() -> RadiusPacketCodec.decode(data)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void decodeParsesCodeIdentifierAuthenticatorAndAttributes() {
        RadiusPacket request = new RadiusPacket();
        request.setCode(RadiusProtocol.ACCESS_REQUEST);
        request.setIdentifier(88);
        byte[] authenticator = new byte[16];
        Arrays.fill(authenticator, (byte) 7);
        request.setAuthenticator(authenticator);
        request.setAttributes(Arrays.asList(
                new RadiusAttribute(1, "alice".getBytes(StandardCharsets.UTF_8)),
                new RadiusAttribute(26, new byte[]{9, 9})));

        byte[] encoded = encode(request);
        RadiusPacket decoded = RadiusPacketCodec.decode(encoded);
        assertThat(decoded.getCode()).isEqualTo(RadiusProtocol.ACCESS_REQUEST);
        assertThat(decoded.getIdentifier()).isEqualTo(88);
        assertThat(decoded.getAuthenticator()).containsExactly(authenticator);
        assertThat(decoded.getAttributes().size()).isEqualTo(2);
        assertThat(decoded.getAttributes().get(0).valueAsString()).isEqualTo("alice");
        assertThat(RadiusProtocol.attrName(decoded.getAttributes().get(1).getType())).isEqualTo("Vendor-Specific");
    }

    @Test
    void encodeResponseComputesAuthenticator() throws Exception {
        RadiusPacket response = new RadiusPacket();
        response.setCode(RadiusProtocol.ACCESS_ACCEPT);
        response.setIdentifier(5);
        response.setAttributes(java.util.Collections.singletonList(
                new RadiusAttribute(RadiusProtocol.ATTR_REPLY_MESSAGE, "ok".getBytes(StandardCharsets.UTF_8))));
        byte[] requestAuth = new byte[16];
        Arrays.fill(requestAuth, (byte) 3);
        byte[] encoded = RadiusPacketCodec.encodeResponse(response, requestAuth, "secret");

        java.security.MessageDigest md = java.security.MessageDigest.getInstance("MD5");
        byte[] verify = Arrays.copyOf(encoded, encoded.length);
        System.arraycopy(requestAuth, 0, verify, 4, 16);
        md.update(verify);
        md.update("secret".getBytes(StandardCharsets.UTF_8));
        byte[] expected = md.digest();
        assertThat(Arrays.copyOfRange(encoded, 4, 20)).containsExactly(expected);
    }

    @Test
    void encodeResponseRejectsOversized() {
        RadiusPacket response = new RadiusPacket();
        response.setCode(RadiusProtocol.ACCESS_ACCEPT);
        byte[] big = new byte[4200];
        response.setAttributes(java.util.Collections.singletonList(new RadiusAttribute(1, big)));
        assertThatThrownBy(() -> RadiusPacketCodec.encodeResponse(response, new byte[16], "secret")).isInstanceOf(IllegalArgumentException.class);
    }

    private byte[] encode(RadiusPacket packet) {
        int length = 20;
        for (RadiusAttribute attribute : packet.getAttributes()) {
            length += 2 + attribute.getValue().length;
        }
        byte[] data = new byte[length];
        data[0] = (byte) packet.getCode();
        data[1] = (byte) packet.getIdentifier();
        data[2] = (byte) (length >> 8);
        data[3] = (byte) length;
        System.arraycopy(packet.getAuthenticator(), 0, data, 4, 16);
        int position = 20;
        for (RadiusAttribute attribute : packet.getAttributes()) {
            data[position++] = (byte) attribute.getType();
            data[position++] = (byte) (attribute.getValue().length + 2);
            System.arraycopy(attribute.getValue(), 0, data, position, attribute.getValue().length);
            position += attribute.getValue().length;
        }
        return data;
    }
}
