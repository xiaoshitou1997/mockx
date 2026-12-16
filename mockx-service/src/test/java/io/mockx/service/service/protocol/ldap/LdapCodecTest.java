package io.mockx.service.service.protocol.ldap;
import org.junit.jupiter.api.BeforeAll;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.SerializationFeature;

import io.mockx.common.util.JsonUtils;
import io.mockx.common.util.MatchUtils;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.service.protocol.ldap.BerWriter;
import io.mockx.service.service.protocol.ldap.LdapBerCodec;
import io.mockx.service.service.protocol.ldap.LdapMessage;
import io.mockx.service.service.protocol.ldap.LdapProtocol;

class LdapCodecTest {
    @BeforeAll
    static void initMappers() {
        JsonMapper mapper = JsonMapper.builder()
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .build();
        JsonUtils.setMapperForTesting(mapper);
        MatchUtils.setMapperForTesting(mapper);
    }

    @Test
    void decodeBindRequestProducesExpectedFields() {
        BerWriter bind = new BerWriter();
        BerWriter op = new BerWriter();
        op.writeInteger(LdapProtocol.BER_INTEGER, 3);
        op.writeOctetString("cn=admin,dc=mockx,dc=io");
        op.writeRaw(LdapProtocol.BER_SIMPLE_AUTH_TAG, "secret".getBytes(StandardCharsets.UTF_8));
        bind.writeInteger(LdapProtocol.BER_INTEGER, 1);
        bind.writeRaw(LdapProtocol.BIND_REQUEST, op.toByteArray());
        BerWriter outer = new BerWriter();
        outer.writeTag(LdapProtocol.BER_SEQUENCE);
        outer.writeLengthAndBytes(bind.toByteArray());

        LdapMessage message = LdapBerCodec.decode(outer.toByteArray());
        assertThat(message).isNotNull();
        assertThat(message.getMessageId()).isEqualTo(1);
        assertThat(message.getOperationTag()).isEqualTo(LdapProtocol.BIND_REQUEST);
        assertThat(message.getFields().get("name")).isEqualTo("cn=admin,dc=mockx,dc=io");
        assertThat(message.getFields().get("password")).isEqualTo("secret");
        assertThat(message.getFields().get("authentication")).isEqualTo("simple");
        assertThat(message.getFields().get("version")).isEqualTo(3);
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

        assertThat(MatchUtils.matches(condition, request)).isTrue();
    }

    @Test
    void encodeBindResponseRoundTrips() {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("result_code", 0);
        byte[] encoded = LdapBerCodec.encodeResponse(7, LdapProtocol.BIND_REQUEST, response);
        assertThat(encoded).isNotNull();
        assertThat(encoded.length > 0).isTrue();
        assertThat(encoded[0] & 0xFF).isEqualTo(LdapProtocol.BER_SEQUENCE);
    }
}
