package io.mockx.service.service.protocol.ldap;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import io.mockx.service.service.protocol.ldap.BerReader;
import io.mockx.service.service.protocol.ldap.BerWriter;
import io.mockx.service.service.protocol.ldap.LdapFilterCodec;
import io.mockx.service.service.protocol.ldap.LdapProtocol;

class LdapFilterCodecTest {

    @Test
    void presenceFilterDecodesToString() {
        BerWriter filter = new BerWriter();
        filter.writeRaw(0x87, "objectClass".getBytes(StandardCharsets.UTF_8));
        assertThat(LdapFilterCodec.decodeFilter(readerOf(filter))).isEqualTo("(objectClass=*)");
    }

    @Test
    void equalityFilterDecodesToString() {
        BerWriter filter = new BerWriter();
        BerWriter body = new BerWriter();
        body.writeOctetString("uid");
        body.writeOctetString("alice");
        filter.writeRaw(0xA3, body.toByteArray());
        assertThat(LdapFilterCodec.decodeFilter(readerOf(filter))).isEqualTo("(uid=alice)");
    }

    @Test
    void substringAnyFilterDecodesToString() {
        BerWriter filter = new BerWriter();
        BerWriter body = new BerWriter();
        body.writeOctetString("cn");
        BerWriter partsSeq = new BerWriter();
        partsSeq.writeTag(LdapProtocol.BER_SEQUENCE);
        BerWriter parts = new BerWriter();
        parts.writeRaw(0x81, "li".getBytes(StandardCharsets.UTF_8));
        partsSeq.writeLengthAndBytes(parts.toByteArray());
        body.writeRawBytes(partsSeq.toByteArray());
        filter.writeRaw(0xA4, body.toByteArray());
        assertThat(LdapFilterCodec.decodeFilter(readerOf(filter))).isEqualTo("(cn=*li)");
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

        assertThat(LdapFilterCodec.decodeFilter(readerOf(not))).isEqualTo("(!(&(|(uid=alice)(uid=alice))(uid=alice)))");
    }

    @Test
    void greaterOrEqualFilterDecodesToString() {
        BerWriter filter = new BerWriter();
        BerWriter body = new BerWriter();
        body.writeOctetString("uidNumber");
        body.writeOctetString("1000");
        filter.writeRaw(0xA5, body.toByteArray());
        assertThat(LdapFilterCodec.decodeFilter(readerOf(filter))).isEqualTo("(uidNumber>=1000)");
    }

    @Test
    void lessOrEqualFilterDecodesToString() {
        BerWriter filter = new BerWriter();
        BerWriter body = new BerWriter();
        body.writeOctetString("uidNumber");
        body.writeOctetString("2000");
        filter.writeRaw(0xA6, body.toByteArray());
        assertThat(LdapFilterCodec.decodeFilter(readerOf(filter))).isEqualTo("(uidNumber<=2000)");
    }

    @Test
    void approxFilterDecodesToString() {
        BerWriter filter = new BerWriter();
        BerWriter body = new BerWriter();
        body.writeOctetString("cn");
        body.writeOctetString("Alfred");
        filter.writeRaw(0xA8, body.toByteArray());
        assertThat(LdapFilterCodec.decodeFilter(readerOf(filter))).isEqualTo("(cn~=Alfred)");
    }

    @Test
    void unknownFilterFallsBackToDescription() {
        BerWriter filter = new BerWriter();
        filter.writeRaw(0xA9, new byte[0]);
        assertThat(LdapFilterCodec.decodeFilter(readerOf(filter))).isEqualTo("(extensible)");
    }

    @Test
    void truncatedFilterIsReportedAsMalformed() {
        BerReader reader = new BerReader(new byte[]{(byte) 0xA3, 0x05, 0x04}, 0, 3);
        assertThatThrownBy(() -> LdapFilterCodec.decodeFilter(reader))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("LDAP search filter could not be decoded");
    }

    private BerReader readerOf(BerWriter writer) {
        byte[] data = writer.toByteArray();
        return new BerReader(data, 0, data.length);
    }
}
