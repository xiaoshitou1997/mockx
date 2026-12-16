package io.mockx.service.service.protocol.radius;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.service.protocol.radius.RadiusAttribute;
import io.mockx.service.service.protocol.radius.RadiusAttributes;
import io.mockx.service.service.protocol.radius.RadiusProtocol;

class RadiusAttributesTest {

    @Test
    void payloadMapsToAttributes() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("reply_message", "hello");
        payload.put("session_timeout", 60);
        payload.put("framed_ip_address", "10.1.2.3");
        List<RadiusAttribute> attributes = RadiusAttributes.fromPayload(payload);
        assertThat(attributes.size()).isEqualTo(3);
        assertThat(attrOfType(attributes, RadiusProtocol.ATTR_REPLY_MESSAGE).valueAsString()).isEqualTo("hello");
        assertThat(attrOfType(attributes, RadiusProtocol.ATTR_SESSION_TIMEOUT).getValue()).containsExactly(new byte[]{0, 0, 0, 60});
        assertThat(attrOfType(attributes, RadiusProtocol.ATTR_FRAMED_IP).getValue()).containsExactly(new byte[]{10, 1, 2, 3});
    }

    private RadiusAttribute attrOfType(List<RadiusAttribute> attributes, int type) {
        return attributes.stream().filter(a -> a.getType() == type).findFirst().orElse(null);
    }

    @Test
    void extraAttributesResolveByNameAndNumber() {
        Map<String, Object> payload = new LinkedHashMap<>();
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("Idle-Timeout", "30");
        extra.put("attr-99", "x");
        extra.put("bogus", "y");
        payload.put("attributes", extra);
        List<RadiusAttribute> attributes = RadiusAttributes.fromPayload(payload);
        assertThat(attributes.size()).isEqualTo(2);
        assertThat(attributes.get(0).getType()).isEqualTo(RadiusProtocol.ATTR_IDLE_TIMEOUT);
        assertThat(attributes.get(0).valueAsString()).isEqualTo("30");
        assertThat(attributes.get(1).getType()).isEqualTo(99);
    }

    @Test
    void nullPayloadYieldsEmpty() {
        assertThat(RadiusAttributes.fromPayload(null).isEmpty()).isTrue();
    }

    @Test
    void codeAndAttrLookupsRoundTrip() {
        assertThat(RadiusProtocol.codeName(RadiusProtocol.ACCESS_REQUEST)).isEqualTo("Access-Request");
        assertThat(RadiusProtocol.codeValue("Access-Request")).isEqualTo(RadiusProtocol.ACCESS_REQUEST);
        assertThat(RadiusProtocol.codeValue("nope")).isEqualTo(-1);
        assertThat(RadiusProtocol.isKnownCode(RadiusProtocol.ACCESS_REQUEST)).isTrue();
        assertThat(RadiusProtocol.attrName(1)).isEqualTo("User-Name");
        assertThat(RadiusProtocol.attrType("User-Name")).isEqualTo(1);
        assertThat(RadiusProtocol.attrName(200)).isEqualTo("Attr-200");
        assertThat(RadiusProtocol.attrType(null)).isEqualTo(-1);
    }
}
