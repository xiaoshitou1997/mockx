package io.mockx;

import io.mockx.service.entity.enums.ProtocolEnum;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ProtocolRouteConflictTest {

    @Test
    void httpRequiresSameMethodAndNormalizedPath() {
        assertThat(ProtocolEnum.HTTP.routesOverlap(route("method", "GET", "path", "/users/{id}"), route("method", "get", "path", "/users/{name}"))).isTrue();
        assertThat(ProtocolEnum.HTTP.routesOverlap(route("method", "GET", "path", "/users"), route("method", "POST", "path", "/users"))).isFalse();
    }

    @Test
    void snmpDetectsOverlappingOidTrees() {
        assertThat(ProtocolEnum.SNMP.routesOverlap(route("pdu_type", "GET", "oid", "1.3.6"), route("pdu_type", "get", "oid", "1.3.6.1"))).isTrue();
        assertThat(ProtocolEnum.SNMP.routesOverlap(route("pdu_type", "GET", "oid", "1.3.6"), route("pdu_type", "SET", "oid", "1.3.6"))).isFalse();
    }

    @Test
    void diameterRequiresSameCommandAndApplication() {
        assertThat(ProtocolEnum.DIAMETER.routesOverlap(route("command_code", 257, "application_id", "0"), route("command_code", "257", "application_id", 0))).isTrue();
        assertThat(ProtocolEnum.DIAMETER.routesOverlap(route("command_code", 257, "application_id", 0), route("command_code", 258, "application_id", 0))).isFalse();
    }

    @Test
    void coapRequiresMethodAndPathRouteKeys() {
        assertThat(ProtocolEnum.COAP.routesOverlap(route("method", "GET", "path", "/sensors/1"), route("method", "get", "path", "/sensors/1"))).isTrue();
        assertThat(ProtocolEnum.COAP.routesOverlap(route("method", "GET", "path", "/sensors/1"), route("method", "POST", "path", "/sensors/1"))).isFalse();
    }

    @Test
    void smppRequiresSameCommandId() {
        assertThat(ProtocolEnum.SMPP.routesOverlap(route("command_id", "submit_sm"), route("command_id", "SUBMIT_SM"))).isTrue();
        assertThat(ProtocolEnum.SMPP.routesOverlap(route("command_id", "submit_sm"), route("command_id", "query_sm"))).isFalse();
    }

    private Map<String, Object> route(Object... entries) {
        Map<String, Object> route = new HashMap<>();
        for (int i = 0; i < entries.length; i += 2) {
            route.put(String.valueOf(entries[i]), entries[i + 1]);
        }
        return route;
    }
}
