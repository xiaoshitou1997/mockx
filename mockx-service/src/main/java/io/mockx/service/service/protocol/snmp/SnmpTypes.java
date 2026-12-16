package io.mockx.service.service.protocol.snmp;

import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.snmp4j.PDU;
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

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;


public final class SnmpTypes {

    private static final Logger log = LoggerFactory.getLogger(SnmpTypes.class);

    private static final Map<String, Integer> ERROR_STATUS;

    static {
        Map<String, Integer> m = new HashMap<>();
        m.put("noError", PDU.noError);
        m.put("tooBig", PDU.tooBig);
        m.put("noSuchName", PDU.noSuchName);
        m.put("badValue", PDU.badValue);
        m.put("readOnly", PDU.readOnly);
        m.put("genErr", PDU.genErr);
        m.put("noAccess", PDU.noAccess);
        m.put("wrongType", PDU.wrongType);
        m.put("wrongLength", PDU.wrongLength);
        m.put("wrongEncoding", PDU.wrongEncoding);
        m.put("wrongValue", PDU.wrongValue);
        m.put("noCreation", PDU.noCreation);
        m.put("inconsistentValue", PDU.inconsistentValue);
        m.put("resourceUnavailable", PDU.resourceUnavailable);
        m.put("commitFailed", PDU.commitFailed);
        m.put("undoFailed", PDU.undoFailed);
        m.put("authorizationError", PDU.authorizationError);
        m.put("notWritable", PDU.notWritable);
        m.put("inconsistentName", PDU.inconsistentName);
        ERROR_STATUS = Collections.unmodifiableMap(m);
    }

    private SnmpTypes() {
    }

    public static int errorStatus(String name) {
        if (name == null) {
            return PDU.noError;
        }
        return ERROR_STATUS.getOrDefault(name, PDU.genErr);
    }

    public static Variable toVariable(String type, Object value) {
        String v = value == null ? "" : String.valueOf(value);
        if (type == null) {
            return new OctetString(v);
        }
        switch (type.toLowerCase()) {
            case "integer":
                return new Integer32(parseInt(v));
            case "object-identifier":
                return new OID(v);
            case "ipaddress":
                return new IpAddress(v);
            case "timeticks":
                return new TimeTicks(parseLong(v));
            case "counter":
                return new Counter32(parseLong(v));
            case "gauge":
                return new Gauge32(parseLong(v));
            case "counter64":
                return new Counter64(parseLong(v));
            case "opaque":
                return new Opaque(v.getBytes(StandardCharsets.UTF_8));
            case "bits":
                return OctetString.fromHexString(v.isEmpty() ? "00" : v);
            case "null":
                return new Null();
            default:
                return new OctetString(v);
        }
    }

    private static int parseInt(String v) {
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            log.warn("SNMP integer value is not a number: value={}", v);
            throw new IllegalArgumentException("SNMP integer value is not a number: " + v, e);
        }
    }

    private static long parseLong(String v) {
        try {
            return Long.parseLong(v.trim());
        } catch (NumberFormatException e) {
            log.warn("SNMP long value is not a number: value={}", v);
            throw new IllegalArgumentException("SNMP long value is not a number: " + v, e);
        }
    }
}
