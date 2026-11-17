package io.mockx.protocol.ldap;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LdapFilterCodecTest {

    @Test
    void presenceFilterDecodesToString() {
        BerWriter filter = new BerWriter();
        filter.writeRaw(0x87, "objectClass".getBytes(StandardCharsets.UTF_8));
        assertEquals("(objectClass=*)", LdapFilterCodec.decodeFilter(readerOf(filter)));
    }

    @Test
    void equalityFilterDecodesToString() {
        BerWriter filter = new BerWriter();
        BerWriter body = new BerWriter();
        body.writeOctetString("uid");
        body.writeOctetString("alice");
        filter.writeRaw(0xA3, body.toByteArray());
        assertEquals("(uid=alice)", LdapFilterCodec.decodeFilter(readerOf(filter)));
    }

    @Test
    void substringAnyFilterDecodesToString() {
        BerWriter filter = new BerWriter();
        BerWriter body = new BerWriter();
        body.writeOctetString("cn");
        BerWriter partsSeq = new BerWriter();
        partsSeq.writeTag(LdapConstants.BER_SEQUENCE);
        BerWriter parts = new BerWriter();
        parts.writeRaw(0x81, "li".getBytes(StandardCharsets.UTF_8));
        partsSeq.writeLengthAndBytes(parts.toByteArray());
        body.writeRawBytes(partsSeq.toByteArray());
        filter.writeRaw(0xA4, body.toByteArray());
        assertEquals("(cn=*li)", LdapFilterCodec.decodeFilter(readerOf(filter)));
    }

    @Test
    void andOrNotFiltersComposeToString() {
        BerWriter equality = new BerWriter();
        BerWriter eqBody = new BerWriter();
        eqBody.writeOctetString("uid");
        eqBody.writeOctetString("alice");
        equality.writeRaw(0xA3, eqBody.toByteArray());

        BerWriter or = new BerWriter();
        or.writeRawBytes(equality.toByteArray());
        or.writeRawBytes(equality.toByteArray());
        BerWriter orChoice = new BerWriter();
        orChoice.writeRaw(0xA1, or.toByteArray());

        BerWriter and = new BerWriter();
        and.writeRawBytes(orChoice.toByteArray());
        and.writeRawBytes(equality.toByteArray());
        BerWriter andChoice = new BerWriter();
        andChoice.writeRaw(0xA0, and.toByteArray());

        BerWriter not = new BerWriter();
        not.writeRaw(0xA2, andChoice.toByteArray());

        // NOT(AND(OR(eq,eq),eq))
        assertEquals("(!(&(|(uid=alice)(uid=alice))(uid=alice)))",
                LdapFilterCodec.decodeFilter(readerOf(not)));
    }

    @Test
    void greaterOrEqualFilterDecodesToString() {
        BerWriter filter = new BerWriter();
        BerWriter body = new BerWriter();
        body.writeOctetString("uidNumber");
        body.writeOctetString("1000");
        filter.writeRaw(0xA5, body.toByteArray());
        assertEquals("(uidNumber>=1000)", LdapFilterCodec.decodeFilter(readerOf(filter)));
    }

    @Test
    void lessOrEqualFilterDecodesToString() {
        BerWriter filter = new BerWriter();
        BerWriter body = new BerWriter();
        body.writeOctetString("uidNumber");
        body.writeOctetString("2000");
        filter.writeRaw(0xA6, body.toByteArray());
        assertEquals("(uidNumber<=2000)", LdapFilterCodec.decodeFilter(readerOf(filter)));
    }

    @Test
    void approxFilterDecodesToString() {
        BerWriter filter = new BerWriter();
        BerWriter body = new BerWriter();
        body.writeOctetString("cn");
        body.writeOctetString("Alfred");
        filter.writeRaw(0xA8, body.toByteArray());
        assertEquals("(cn~=Alfred)", LdapFilterCodec.decodeFilter(readerOf(filter)));
    }

    @Test
    void unknownFilterFallsBackToDescription() {
        BerWriter filter = new BerWriter();
        filter.writeRaw(0xA9, new byte[0]);
        assertEquals("(extensible)", LdapFilterCodec.decodeFilter(readerOf(filter)));
    }

    @Test
    void truncatedFilterFallsBackToUnknown() {
        BerReader reader = new BerReader(new byte[]{(byte) 0xA3, 0x05, 0x04}, 0, 3);
        assertEquals("(unknown-filter)", LdapFilterCodec.decodeFilter(reader));
    }

    private BerReader readerOf(BerWriter writer) {
        byte[] data = writer.toByteArray();
        return new BerReader(data, 0, data.length);
    }
}
