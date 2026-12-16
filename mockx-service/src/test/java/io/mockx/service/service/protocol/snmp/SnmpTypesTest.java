package io.mockx.service.service.protocol.snmp;

import org.junit.jupiter.api.Test;
import org.snmp4j.smi.Counter32;
import org.snmp4j.smi.Counter64;
import org.snmp4j.smi.Gauge32;
import org.snmp4j.smi.Integer32;
import org.snmp4j.smi.IpAddress;
import org.snmp4j.smi.Null;
import org.snmp4j.smi.OID;
import org.snmp4j.smi.OctetString;
import org.snmp4j.smi.Opaque;
import org.snmp4j.smi.TimeTicks;
import org.snmp4j.smi.Variable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import io.mockx.service.service.protocol.snmp.SnmpTypes;

class SnmpTypesTest {

    @Test
    void errorStatusKnownNames() {
        assertThat(SnmpTypes.errorStatus("noError")).isEqualTo(org.snmp4j.PDU.noError);
        assertThat(SnmpTypes.errorStatus("noSuchName")).isEqualTo(org.snmp4j.PDU.noSuchName);
        assertThat(SnmpTypes.errorStatus("tooBig")).isEqualTo(org.snmp4j.PDU.tooBig);
        assertThat(SnmpTypes.errorStatus("genErr")).isEqualTo(org.snmp4j.PDU.genErr);
    }

    @Test
    void errorStatusNullReturnsNoError() {
        assertThat(SnmpTypes.errorStatus(null)).isEqualTo(org.snmp4j.PDU.noError);
    }

    @Test
    void errorStatusUnknownReturnsGenErr() {
        assertThat(SnmpTypes.errorStatus("bogusError")).isEqualTo(org.snmp4j.PDU.genErr);
    }

    @Test
    void nullTypeDefaultsToOctetString() {
        Variable v = SnmpTypes.toVariable(null, "abc");
        assertThat(v instanceof OctetString).isTrue();
        assertThat(v.toString()).isEqualTo("abc");
    }

    @Test
    void nullValueDefaultsToEmpty() {
        OctetString v = (OctetString) SnmpTypes.toVariable("string", null);
        assertThat(v.toString()).isEqualTo("");
    }

    @Test
    void integerType() {
        assertThat(SnmpTypes.toVariable("INTEGER", "42") instanceof Integer32).isTrue();
        assertThat(((Integer32) SnmpTypes.toVariable("INTEGER", "42")).getValue()).isEqualTo(42);
    }

    @Test
    void integerTypeRejectsNonNumericValue() {
        assertThatThrownBy(() -> SnmpTypes.toVariable("INTEGER", "abc"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SNMP integer value is not a number");
    }

    @Test
    void objectIdentifierType() {
        assertThat(SnmpTypes.toVariable("OBJECT-IDENTIFIER", "1.3.6.1.2.1.1.1") instanceof OID).isTrue();
    }

    @Test
    void ipAddressType() {
        assertThat(SnmpTypes.toVariable("IPADDRESS", "127.0.0.1") instanceof IpAddress).isTrue();
    }

    @Test
    void timeticksType() {
        assertThat(SnmpTypes.toVariable("TIMETICKS", "1000") instanceof TimeTicks).isTrue();
        assertThat(((TimeTicks) SnmpTypes.toVariable("TIMETICKS", "1000")).getValue()).isEqualTo(1000);
    }

    @Test
    void counterGaugeCounter64Types() {
        assertThat(SnmpTypes.toVariable("COUNTER", "5") instanceof Counter32).isTrue();
        assertThat(SnmpTypes.toVariable("GAUGE", "5") instanceof Gauge32).isTrue();
        assertThat(SnmpTypes.toVariable("COUNTER64", "5") instanceof Counter64).isTrue();
    }

    @Test
    void opaqueType() {
        Variable v = SnmpTypes.toVariable("OPAQUE", "hi");
        assertThat(v instanceof Opaque).isTrue();
        assertThat(new String((byte[]) ((Opaque) v).getValue())).isEqualTo("hi");
    }

    @Test
    void bitsType() {
        OctetString v = (OctetString) SnmpTypes.toVariable("BITS", "0f");
        assertThat(v.length()).isEqualTo(1);
    }

    @Test
    void nullType() {
        assertThat(SnmpTypes.toVariable("NULL", "x") instanceof Null).isTrue();
    }

    @Test
    void unknownTypeDefaultsToOctetString() {
        assertThat(SnmpTypes.toVariable("WEIRD", "v") instanceof OctetString).isTrue();
    }
}
