package io.mockx.protocol.radius;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RadiusAttributesTest {

    @Test
    void payloadMapsToAttributes() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("reply_message", "hello");
        payload.put("session_timeout", 60);
        payload.put("framed_ip_address", "10.1.2.3");
        List<RadiusAttribute> attributes = RadiusAttributes.fromPayload(payload);
        assertEquals(3, attributes.size());
        assertEquals("hello", attrOfType(attributes, RadiusConstants.ATTR_REPLY_MESSAGE).valueAsString());
        assertArrayEquals(new byte[]{0, 0, 0, 60},
                attrOfType(attributes, RadiusConstants.ATTR_SESSION_TIMEOUT).getValue());
        assertArrayEquals(new byte[]{10, 1, 2, 3},
                attrOfType(attributes, RadiusConstants.ATTR_FRAMED_IP).getValue());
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
        assertEquals(2, attributes.size());
        assertEquals(RadiusConstants.ATTR_IDLE_TIMEOUT, attributes.get(0).getType());
        assertEquals("30", attributes.get(0).valueAsString());
        assertEquals(99, attributes.get(1).getType());
    }

    @Test
    void nullPayloadYieldsEmpty() {
        assertTrue(RadiusAttributes.fromPayload(null).isEmpty());
    }

    @Test
    void codeAndAttrLookupsRoundTrip() {
        assertEquals("Access-Request", RadiusConstants.codeName(RadiusConstants.ACCESS_REQUEST));
        assertEquals(RadiusConstants.ACCESS_REQUEST, RadiusConstants.codeValue("Access-Request"));
        assertEquals(-1, RadiusConstants.codeValue("nope"));
        assertTrue(RadiusConstants.isKnownCode(RadiusConstants.ACCESS_REQUEST));
        assertEquals("User-Name", RadiusConstants.attrName(1));
        assertEquals(1, RadiusConstants.attrType("User-Name"));
        assertEquals("Attr-200", RadiusConstants.attrName(200));
        assertEquals(-1, RadiusConstants.attrType(null));
    }
}
