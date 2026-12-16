package io.mockx.service.service.protocol.ldap;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import io.mockx.service.service.protocol.ldap.BerWriter;
import io.mockx.service.service.protocol.ldap.LdapBerCodec;
import io.mockx.service.service.protocol.ldap.LdapMessage;
import io.mockx.service.service.protocol.ldap.LdapProtocol;

class LdapBerCodecTest {

    @Test
    void decodeBindRequestProducesExpectedFields() {
        LdapMessage message = LdapBerCodec.decode(bindFrame("cn=admin,dc=mockx,dc=io", "secret"));
        assertThat(message.getMessageId()).isEqualTo(1);
        assertThat(message.getOperationTag()).isEqualTo(LdapProtocol.BIND_REQUEST);
        assertThat(message.getFields().get("name")).isEqualTo("cn=admin,dc=mockx,dc=io");
        assertThat(message.getFields().get("password")).isEqualTo("secret");
        assertThat(message.getFields().get("authentication")).isEqualTo("simple");
        assertThat(message.getFields().get("version")).isEqualTo(3);
    }

    @Test
    void decodeSaslBindMarksAuthentication() {
        BerWriter bind = new BerWriter();
        BerWriter op = new BerWriter();
        op.writeInteger(LdapProtocol.BER_INTEGER, 3);
        op.writeOctetString("cn=admin");
        op.writeRaw(0xA3, new byte[0]);
        bind.writeInteger(LdapProtocol.BER_INTEGER, 1);
        bind.writeRaw(LdapProtocol.BIND_REQUEST, op.toByteArray());
        BerWriter outer = new BerWriter();
        outer.writeTag(LdapProtocol.BER_SEQUENCE);
        outer.writeLengthAndBytes(bind.toByteArray());

        Map<String, Object> fields = LdapBerCodec.decode(outer.toByteArray()).getFields();
        assertThat(fields.get("authentication")).isEqualTo("sasl");
    }

    @Test
    void decodeSearchRequestProducesExpectedFields() {
        BerWriter op = new BerWriter();
        op.writeOctetString("dc=mockx,dc=io");
        op.writeInteger(LdapProtocol.BER_ENUMERATED, 2);
        op.writeInteger(LdapProtocol.BER_ENUMERATED, 0);
        op.writeInteger(LdapProtocol.BER_INTEGER, 100);
        op.writeInteger(LdapProtocol.BER_INTEGER, 30);
        op.writeBoolean(false);
        BerWriter filter = new BerWriter();
        filter.writeRaw(0x87, "objectClass".getBytes(StandardCharsets.UTF_8));
        op.writeRawBytes(filter.toByteArray());
        BerWriter attrs = new BerWriter();
        attrs.writeTag(LdapProtocol.BER_SEQUENCE);
        attrs.writeLengthAndBytes(new byte[0]);
        op.writeRawBytes(attrs.toByteArray());

        BerWriter message = new BerWriter();
        message.writeInteger(LdapProtocol.BER_INTEGER, 5);
        message.writeRaw(LdapProtocol.SEARCH_REQUEST, op.toByteArray());
        BerWriter outer = new BerWriter();
        outer.writeTag(LdapProtocol.BER_SEQUENCE);
        outer.writeLengthAndBytes(message.toByteArray());

        Map<String, Object> fields = LdapBerCodec.decode(outer.toByteArray()).getFields();
        assertThat(fields.get("base_dn")).isEqualTo("dc=mockx,dc=io");
        assertThat(fields.get("scope")).isEqualTo(2);
        assertThat(fields.get("size_limit")).isEqualTo(100);
        assertThat(fields.get("time_limit")).isEqualTo(30);
        assertThat(fields.get("types_only")).isEqualTo(Boolean.FALSE);
        assertThat(fields.get("filter")).isEqualTo("(objectClass=*)");
    }

    @Test
    void decodeCompareAndAbandon() {
        BerWriter compare = new BerWriter();
        BerWriter op = new BerWriter();
        op.writeOctetString("uid=alice,dc=x");
        BerWriter ava = new BerWriter();
        ava.writeOctetString("sn");
        ava.writeOctetString("Smith");
        op.writeRaw(LdapProtocol.BER_SEQUENCE, ava.toByteArray());
        compare.writeInteger(LdapProtocol.BER_INTEGER, 3);
        compare.writeRaw(LdapProtocol.COMPARE_REQUEST, op.toByteArray());
        BerWriter outer = new BerWriter();
        outer.writeTag(LdapProtocol.BER_SEQUENCE);
        outer.writeLengthAndBytes(compare.toByteArray());

        Map<String, Object> fields = LdapBerCodec.decode(outer.toByteArray()).getFields();
        assertThat(fields.get("entry_dn")).isEqualTo("uid=alice,dc=x");

        BerWriter abandon = new BerWriter();
        BerWriter abandonOp = new BerWriter();
        abandonOp.writeInteger(LdapProtocol.BER_INTEGER, 1);
        abandon.writeInteger(LdapProtocol.BER_INTEGER, 2);
        abandon.writeRaw(LdapProtocol.ABANDON_REQUEST, abandonOp.toByteArray());
        BerWriter outer2 = new BerWriter();
        outer2.writeTag(LdapProtocol.BER_SEQUENCE);
        outer2.writeLengthAndBytes(abandon.toByteArray());
        assertThat(LdapBerCodec.decode(outer2.toByteArray()).getFields().get("abandon_id")).isEqualTo(1);
    }

    @Test
    void decodeUnbindAndExtendedSkipBodies() {
        BerWriter unbind = new BerWriter();
        unbind.writeInteger(LdapProtocol.BER_INTEGER, 9);
        unbind.writeRaw(LdapProtocol.UNBIND_REQUEST, new byte[0]);
        BerWriter outer = new BerWriter();
        outer.writeTag(LdapProtocol.BER_SEQUENCE);
        outer.writeLengthAndBytes(unbind.toByteArray());
        assertThat(LdapBerCodec.decode(outer.toByteArray()).getOperationTag()).isEqualTo(LdapProtocol.UNBIND_REQUEST);

        BerWriter extended = new BerWriter();
        BerWriter extOp = new BerWriter();
        extOp.writeRaw(0x80, "1.3.6.1.4.1.1466.20037".getBytes(StandardCharsets.UTF_8));
        extended.writeInteger(LdapProtocol.BER_INTEGER, 10);
        extended.writeRaw(LdapProtocol.EXTENDED_REQUEST, extOp.toByteArray());
        BerWriter outer2 = new BerWriter();
        outer2.writeTag(LdapProtocol.BER_SEQUENCE);
        outer2.writeLengthAndBytes(extended.toByteArray());
        assertThat(LdapBerCodec.decode(outer2.toByteArray()).getOperationTag()).isEqualTo(LdapProtocol.EXTENDED_REQUEST);
    }

    @Test
    void writeOperationSkippedGracefully() {
        BerWriter modify = new BerWriter();
        BerWriter op = new BerWriter();
        op.writeOctetString("uid=alice,dc=x");
        BerWriter changes = new BerWriter();
        changes.writeTag(LdapProtocol.BER_SEQUENCE);
        changes.writeLengthAndBytes(new byte[0]);
        op.writeRawBytes(changes.toByteArray());
        modify.writeInteger(LdapProtocol.BER_INTEGER, 4);
        modify.writeRaw(LdapProtocol.MODIFY_REQUEST, op.toByteArray());
        BerWriter outer = new BerWriter();
        outer.writeTag(LdapProtocol.BER_SEQUENCE);
        outer.writeLengthAndBytes(modify.toByteArray());

        Map<String, Object> fields = LdapBerCodec.decode(outer.toByteArray()).getFields();
        assertThat(fields.isEmpty()).isTrue();
    }

    @Test
    void incompleteDataReturnsNull() {
        assertThat(LdapBerCodec.decode(new byte[]{0x30, 0x30})).isNull();
        assertThat(LdapBerCodec.decode(new byte[0])).isNull();
    }

    @Test
    void nonSequenceMessageRejected() {
        assertThatThrownBy(() -> LdapBerCodec.decode(new byte[]{0x31, 0x00})).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void encodeBindResponseRoundTrips() {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("result_code", 0);
        byte[] encoded = LdapBerCodec.encodeResponse(7, LdapProtocol.BIND_REQUEST, response);
        assertThat(encoded[0] & 0xFF).isEqualTo(LdapProtocol.BER_SEQUENCE);
        assertThat(encoded.length > 0).isTrue();
    }

    @Test
    void encodeSearchResponseContainsEntryAndDone() {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("dn", "uid=bob,dc=x");
        Map<String, Object> attrs = new LinkedHashMap<>();
        attrs.put("objectClass", Arrays.asList("top", "person"));
        attrs.put("cn", "Bob");
        entry.put("attributes", attrs);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("result_code", 0);
        response.put("entries", Collections.singletonList((Object) entry));

        byte[] encoded = LdapBerCodec.encodeResponse(1, LdapProtocol.SEARCH_REQUEST, response);
        assertThat(encoded[0] & 0xFF).isEqualTo(LdapProtocol.BER_SEQUENCE);
        byte[] doneOnly = LdapBerCodec.encodeResponse(1, LdapProtocol.SEARCH_REQUEST,
                Collections.singletonMap("result_code", (Object) 0));
        assertThat(encoded.length > doneOnly.length).isTrue();
    }

    private byte[] bindFrame(String name, String password) {
        BerWriter bind = new BerWriter();
        BerWriter op = new BerWriter();
        op.writeInteger(LdapProtocol.BER_INTEGER, 3);
        op.writeOctetString(name);
        op.writeRaw(LdapProtocol.BER_SIMPLE_AUTH_TAG, password.getBytes(StandardCharsets.UTF_8));
        bind.writeInteger(LdapProtocol.BER_INTEGER, 1);
        bind.writeRaw(LdapProtocol.BIND_REQUEST, op.toByteArray());
        BerWriter outer = new BerWriter();
        outer.writeTag(LdapProtocol.BER_SEQUENCE);
        outer.writeLengthAndBytes(bind.toByteArray());
        return outer.toByteArray();
    }
}
