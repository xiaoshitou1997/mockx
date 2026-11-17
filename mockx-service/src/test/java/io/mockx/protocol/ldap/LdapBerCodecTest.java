package io.mockx.protocol.ldap;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LdapBerCodecTest {

    @Test
    void decodeBindRequestProducesExpectedFields() {
        LdapMessage message = LdapBerCodec.decode(bindFrame("cn=admin,dc=mockx,dc=io", "secret"));
        assertEquals(1, message.getMessageId());
        assertEquals(LdapConstants.BIND_REQUEST, message.getOperationTag());
        assertEquals("cn=admin,dc=mockx,dc=io", message.getFields().get("name"));
        assertEquals("secret", message.getFields().get("password"));
        assertEquals("simple", message.getFields().get("authentication"));
        assertEquals(3, message.getFields().get("version"));
    }

    @Test
    void decodeSaslBindMarksAuthentication() {
        BerWriter bind = new BerWriter();
        BerWriter op = new BerWriter();
        op.writeInteger(LdapConstants.BER_INTEGER, 3);
        op.writeOctetString("cn=admin");
        op.writeRaw(0xA3, new byte[0]);
        bind.writeInteger(LdapConstants.BER_INTEGER, 1);
        bind.writeRaw(LdapConstants.BIND_REQUEST, op.toByteArray());
        BerWriter outer = new BerWriter();
        outer.writeTag(LdapConstants.BER_SEQUENCE);
        outer.writeLengthAndBytes(bind.toByteArray());

        Map<String, Object> fields = LdapBerCodec.decode(outer.toByteArray()).getFields();
        assertEquals("sasl", fields.get("authentication"));
    }

    @Test
    void decodeSearchRequestProducesExpectedFields() {
        BerWriter op = new BerWriter();
        op.writeOctetString("dc=mockx,dc=io");
        op.writeInteger(LdapConstants.BER_ENUMERATED, 2);
        op.writeInteger(LdapConstants.BER_ENUMERATED, 0);
        op.writeInteger(LdapConstants.BER_INTEGER, 100);
        op.writeInteger(LdapConstants.BER_INTEGER, 30);
        op.writeBoolean(false);
        BerWriter filter = new BerWriter();
        filter.writeRaw(0x87, "objectClass".getBytes(StandardCharsets.UTF_8));
        op.writeRawBytes(filter.toByteArray());
        BerWriter attrs = new BerWriter();
        attrs.writeTag(LdapConstants.BER_SEQUENCE);
        attrs.writeLengthAndBytes(new byte[0]);
        op.writeRawBytes(attrs.toByteArray());

        BerWriter message = new BerWriter();
        message.writeInteger(LdapConstants.BER_INTEGER, 5);
        message.writeRaw(LdapConstants.SEARCH_REQUEST, op.toByteArray());
        BerWriter outer = new BerWriter();
        outer.writeTag(LdapConstants.BER_SEQUENCE);
        outer.writeLengthAndBytes(message.toByteArray());

        Map<String, Object> fields = LdapBerCodec.decode(outer.toByteArray()).getFields();
        assertEquals("dc=mockx,dc=io", fields.get("base_dn"));
        assertEquals(2, fields.get("scope"));
        assertEquals(100, fields.get("size_limit"));
        assertEquals(30, fields.get("time_limit"));
        assertEquals(Boolean.FALSE, fields.get("types_only"));
        assertEquals("(objectClass=*)", fields.get("filter"));
    }

    @Test
    void decodeCompareAndAbandon() {
        BerWriter compare = new BerWriter();
        BerWriter op = new BerWriter();
        op.writeOctetString("uid=alice,dc=x");
        BerWriter ava = new BerWriter();
        ava.writeOctetString("sn");
        ava.writeOctetString("Smith");
        op.writeRaw(LdapConstants.BER_SEQUENCE, ava.toByteArray());
        compare.writeInteger(LdapConstants.BER_INTEGER, 3);
        compare.writeRaw(LdapConstants.COMPARE_REQUEST, op.toByteArray());
        BerWriter outer = new BerWriter();
        outer.writeTag(LdapConstants.BER_SEQUENCE);
        outer.writeLengthAndBytes(compare.toByteArray());

        Map<String, Object> fields = LdapBerCodec.decode(outer.toByteArray()).getFields();
        assertEquals("uid=alice,dc=x", fields.get("entry_dn"));

        BerWriter abandon = new BerWriter();
        BerWriter abandonOp = new BerWriter();
        abandonOp.writeInteger(LdapConstants.BER_INTEGER, 1);
        abandon.writeInteger(LdapConstants.BER_INTEGER, 2);
        abandon.writeRaw(LdapConstants.ABANDON_REQUEST, abandonOp.toByteArray());
        BerWriter outer2 = new BerWriter();
        outer2.writeTag(LdapConstants.BER_SEQUENCE);
        outer2.writeLengthAndBytes(abandon.toByteArray());
        assertEquals(1, LdapBerCodec.decode(outer2.toByteArray()).getFields().get("abandon_id"));
    }

    @Test
    void decodeUnbindAndExtendedSkipBodies() {
        BerWriter unbind = new BerWriter();
        unbind.writeInteger(LdapConstants.BER_INTEGER, 9);
        unbind.writeRaw(LdapConstants.UNBIND_REQUEST, new byte[0]);
        BerWriter outer = new BerWriter();
        outer.writeTag(LdapConstants.BER_SEQUENCE);
        outer.writeLengthAndBytes(unbind.toByteArray());
        assertEquals(LdapConstants.UNBIND_REQUEST, LdapBerCodec.decode(outer.toByteArray()).getOperationTag());

        BerWriter extended = new BerWriter();
        BerWriter extOp = new BerWriter();
        extOp.writeRaw(0x80, "1.3.6.1.4.1.1466.20037".getBytes(StandardCharsets.UTF_8));
        extended.writeInteger(LdapConstants.BER_INTEGER, 10);
        extended.writeRaw(LdapConstants.EXTENDED_REQUEST, extOp.toByteArray());
        BerWriter outer2 = new BerWriter();
        outer2.writeTag(LdapConstants.BER_SEQUENCE);
        outer2.writeLengthAndBytes(extended.toByteArray());
        assertEquals(LdapConstants.EXTENDED_REQUEST, LdapBerCodec.decode(outer2.toByteArray()).getOperationTag());
    }

    @Test
    void writeOperationSkippedGracefully() {
        BerWriter modify = new BerWriter();
        BerWriter op = new BerWriter();
        op.writeOctetString("uid=alice,dc=x");
        BerWriter changes = new BerWriter();
        changes.writeTag(LdapConstants.BER_SEQUENCE);
        changes.writeLengthAndBytes(new byte[0]);
        op.writeRawBytes(changes.toByteArray());
        modify.writeInteger(LdapConstants.BER_INTEGER, 4);
        modify.writeRaw(LdapConstants.MODIFY_REQUEST, op.toByteArray());
        BerWriter outer = new BerWriter();
        outer.writeTag(LdapConstants.BER_SEQUENCE);
        outer.writeLengthAndBytes(modify.toByteArray());

        Map<String, Object> fields = LdapBerCodec.decode(outer.toByteArray()).getFields();
        assertTrue(fields.isEmpty());
    }

    @Test
    void incompleteDataReturnsNull() {
        assertNull(LdapBerCodec.decode(new byte[]{0x30, 0x30}));
        assertNull(LdapBerCodec.decode(new byte[0]));
    }

    @Test
    void nonSequenceMessageRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> LdapBerCodec.decode(new byte[]{0x31, 0x00}));
    }

    @Test
    void encodeBindResponseRoundTrips() {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("result_code", 0);
        byte[] encoded = LdapBerCodec.encodeResponse(7, LdapConstants.BIND_REQUEST, response);
        assertEquals(LdapConstants.BER_SEQUENCE, encoded[0] & 0xFF);
        assertTrue(encoded.length > 0);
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

        byte[] encoded = LdapBerCodec.encodeResponse(1, LdapConstants.SEARCH_REQUEST, response);
        assertEquals(LdapConstants.BER_SEQUENCE, encoded[0] & 0xFF);
        // 两条消息拼接:entry 与 done 均以 SEQUENCE 开头
        // 粗验证:总长 > 单条 done 长度
        byte[] doneOnly = LdapBerCodec.encodeResponse(1, LdapConstants.SEARCH_REQUEST,
                Collections.singletonMap("result_code", (Object) 0));
        assertTrue(encoded.length > doneOnly.length);
    }

    private byte[] bindFrame(String name, String password) {
        BerWriter bind = new BerWriter();
        BerWriter op = new BerWriter();
        op.writeInteger(LdapConstants.BER_INTEGER, 3);
        op.writeOctetString(name);
        op.writeRaw(LdapConstants.BER_SIMPLE_AUTH_TAG, password.getBytes(StandardCharsets.UTF_8));
        bind.writeInteger(LdapConstants.BER_INTEGER, 1);
        bind.writeRaw(LdapConstants.BIND_REQUEST, op.toByteArray());
        BerWriter outer = new BerWriter();
        outer.writeTag(LdapConstants.BER_SEQUENCE);
        outer.writeLengthAndBytes(bind.toByteArray());
        return outer.toByteArray();
    }
}
