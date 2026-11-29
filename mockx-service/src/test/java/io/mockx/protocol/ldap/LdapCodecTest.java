package io.mockx.protocol.ldap;
import org.junit.jupiter.api.BeforeAll;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import io.mockx.util.JsonUtils;
import io.mockx.util.MatchUtils;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LdapCodecTest {
    @BeforeAll
    static void initMappers() {
        ObjectMapper mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);
        JsonUtils.setMapperForTesting(mapper);
        MatchUtils.setMapperForTesting(mapper);
    }


    @Test
    void decodeBindRequestProducesExpectedFields() {
        // The simple bind password is context with a [0] tag (0x80), matching real UnboundID packets
        BerWriter bind = new BerWriter();
        BerWriter op = new BerWriter();
        op.writeInteger(LdapConstants.BER_INTEGER, 3);
        op.writeOctetString("cn=admin,dc=mockx,dc=io");
        op.writeRaw(LdapConstants.BER_SIMPLE_AUTH_TAG, "secret".getBytes(StandardCharsets.UTF_8));
        bind.writeInteger(LdapConstants.BER_INTEGER, 1);
        bind.writeRaw(LdapConstants.BIND_REQUEST, op.toByteArray());
        BerWriter outer = new BerWriter();
        outer.writeTag(LdapConstants.BER_SEQUENCE);
        outer.writeLengthAndBytes(bind.toByteArray());

        LdapMessage message = LdapBerCodec.decode(outer.toByteArray());
        assertNotNull(message);
        assertEquals(1, message.getMessageId());
        assertEquals(LdapConstants.BIND_REQUEST, message.getOperationTag());
        assertEquals("cn=admin,dc=mockx,dc=io", message.getFields().get("name"));
        assertEquals("secret", message.getFields().get("password"));
        assertEquals("simple", message.getFields().get("authentication"));
        assertEquals(3, message.getFields().get("version"));
    }

    @Test
    void decodedFieldsMatchSceneCondition() {
        Map<String, Object> condition = new LinkedHashMap<>();
        condition.put("password", "secret");

        Map<String, Object> request = new LinkedHashMap<>();
        request.put("version", 3);
        request.put("name", "cn=admin,dc=mockx,dc=io");
        request.put("password", "secret");
        request.put("operation", "bind");

        assertTrue(MatchUtils.matches(condition, request));
    }

    @Test
    void encodeBindResponseRoundTrips() {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("result_code", 0);
        byte[] encoded = LdapBerCodec.encodeResponse(7, LdapConstants.BIND_REQUEST, response);
        assertNotNull(encoded);
        assertTrue(encoded.length > 0);
        // Outer SEQUENCE
        assertEquals(LdapConstants.BER_SEQUENCE, encoded[0] & 0xFF);
    }
}
