package io.mockx.protocol.snmp;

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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SnmpTypesTest {

    @Test
    void errorStatusKnownNames() {
        assertEquals(org.snmp4j.PDU.noError, SnmpTypes.errorStatus("noError"));
        assertEquals(org.snmp4j.PDU.noSuchName, SnmpTypes.errorStatus("noSuchName"));
        assertEquals(org.snmp4j.PDU.tooBig, SnmpTypes.errorStatus("tooBig"));
        assertEquals(org.snmp4j.PDU.genErr, SnmpTypes.errorStatus("genErr"));
    }

    @Test
    void errorStatusNullReturnsNoError() {
        assertEquals(org.snmp4j.PDU.noError, SnmpTypes.errorStatus(null));
    }

    @Test
    void errorStatusUnknownReturnsGenErr() {
        assertEquals(org.snmp4j.PDU.genErr, SnmpTypes.errorStatus("bogusError"));
    }

    @Test
    void nullTypeDefaultsToOctetString() {
        Variable v = SnmpTypes.toVariable(null, "abc");
        assertTrue(v instanceof OctetString);
        assertEquals("abc", v.toString());
    }

    @Test
    void nullValueDefaultsToEmpty() {
        OctetString v = (OctetString) SnmpTypes.toVariable("string", null);
        assertEquals("", v.toString());
    }

    @Test
    void integerType() {
        assertTrue(SnmpTypes.toVariable("INTEGER", "42") instanceof Integer32);
        assertEquals(42, ((Integer32) SnmpTypes.toVariable("INTEGER", "42")).getValue());
        assertEquals(0, ((Integer32) SnmpTypes.toVariable("INTEGER", "abc")).getValue());
    }

    @Test
    void objectIdentifierType() {
        assertTrue(SnmpTypes.toVariable("OBJECT-IDENTIFIER", "1.3.6.1.2.1.1.1") instanceof OID);
    }

    @Test
    void ipAddressType() {
        assertTrue(SnmpTypes.toVariable("IPADDRESS", "127.0.0.1") instanceof IpAddress);
    }

    @Test
    void timeticksType() {
        assertTrue(SnmpTypes.toVariable("TIMETICKS", "1000") instanceof TimeTicks);
        assertEquals(1000, ((TimeTicks) SnmpTypes.toVariable("TIMETICKS", "1000")).getValue());
    }

    @Test
    void counterGaugeCounter64Types() {
        assertTrue(SnmpTypes.toVariable("COUNTER", "5") instanceof Counter32);
        assertTrue(SnmpTypes.toVariable("GAUGE", "5") instanceof Gauge32);
        assertTrue(SnmpTypes.toVariable("COUNTER64", "5") instanceof Counter64);
    }

    @Test
    void opaqueType() {
        Variable v = SnmpTypes.toVariable("OPAQUE", "hi");
        assertTrue(v instanceof Opaque);
        assertEquals("hi", new String((byte[]) ((Opaque) v).getValue()));
    }

    @Test
    void bitsType() {
        OctetString v = (OctetString) SnmpTypes.toVariable("BITS", "0f");
        assertEquals(1, v.length());
    }

    @Test
    void nullType() {
        assertTrue(SnmpTypes.toVariable("NULL", "x") instanceof Null);
    }

    @Test
    void unknownTypeDefaultsToOctetString() {
        assertTrue(SnmpTypes.toVariable("WEIRD", "v") instanceof OctetString);
    }
}