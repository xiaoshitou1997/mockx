package io.mockx;

import io.mockx.enums.Protocol;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProtocolRouteConflictTest {

    @Test
    void httpRequiresSameMethodAndNormalizedPath() {
        assertTrue(Protocol.HTTP.routesOverlap(route("method", "GET", "path", "/users/{id}"),
                route("method", "get", "path", "/users/{name}")));
        assertFalse(Protocol.HTTP.routesOverlap(route("method", "GET", "path", "/users"),
                route("method", "POST", "path", "/users")));
    }

    @Test
    void snmpDetectsOverlappingOidTrees() {
        assertTrue(Protocol.SNMP.routesOverlap(route("pdu_type", "GET", "oid", "1.3.6"),
                route("pdu_type", "get", "oid", "1.3.6.1")));
        assertFalse(Protocol.SNMP.routesOverlap(route("pdu_type", "GET", "oid", "1.3.6"),
                route("pdu_type", "SET", "oid", "1.3.6")));
    }

    @Test
    void diameterRequiresSameCommandAndApplication() {
        assertTrue(Protocol.DIAMETER.routesOverlap(route("command_code", 257, "application_id", "0"),
                route("command_code", "257", "application_id", 0)));
        assertFalse(Protocol.DIAMETER.routesOverlap(route("command_code", 257, "application_id", 0),
                route("command_code", 258, "application_id", 0)));
    }

    @Test
    void coapRequiresMethodAndPathRouteKeys() {
        assertTrue(Protocol.COAP.routesOverlap(route("method", "GET", "path", "/sensors/1"),
                route("method", "get", "path", "/sensors/1")));
        assertFalse(Protocol.COAP.routesOverlap(route("method", "GET", "path", "/sensors/1"),
                route("method", "POST", "path", "/sensors/1")));
    }

    @Test
    void smppRequiresSameCommandId() {
        assertTrue(Protocol.SMPP.routesOverlap(route("command_id", "submit_sm"),
                route("command_id", "SUBMIT_SM")));
        assertFalse(Protocol.SMPP.routesOverlap(route("command_id", "submit_sm"),
                route("command_id", "query_sm")));
    }

    private Map<String, Object> route(Object... entries) {
        Map<String, Object> route = new HashMap<>();
        for (int i = 0; i < entries.length; i += 2) {
            route.put(String.valueOf(entries[i]), entries[i + 1]);
        }
        return route;
    }
}
