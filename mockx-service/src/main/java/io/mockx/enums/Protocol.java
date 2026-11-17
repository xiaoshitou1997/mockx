package io.mockx.enums;

import io.mockx.protocol.ProtocolServer;
import io.mockx.protocol.diameter.DiameterProtocolServer;
import io.mockx.protocol.http.HttpProtocolServer;
import io.mockx.protocol.snmp.SnmpProtocolServer;
import io.mockx.protocol.coap.CoapProtocolServer;
import io.mockx.protocol.websocket.WebSocketProtocolServer;
import io.mockx.protocol.smpp.SmppProtocolServer;
import io.mockx.protocol.ldap.LdapProtocolServer;
import io.mockx.protocol.radius.RadiusProtocolServer;

import java.util.Map;

public enum Protocol {

    HTTP(HttpProtocolServer.class) {
        @Override
        protected boolean routesOverlapInternal(Map<String, Object> routeA, Map<String, Object> routeB) {
            if (!sameText(routeA.get("method"), routeB.get("method"))) {
                return false;
            }
            String pathA = String.valueOf(routeA.get("path")).replaceAll("\\{[^}]+\\}", "{}");
            String pathB = String.valueOf(routeB.get("path")).replaceAll("\\{[^}]+\\}", "{}");
            return pathA.equals(pathB);
        }
    },
    SNMP(SnmpProtocolServer.class) {
        @Override
        protected boolean routesOverlapInternal(Map<String, Object> routeA, Map<String, Object> routeB) {
            if (!sameText(routeA.get("pdu_type"), routeB.get("pdu_type"))) {
                return false;
            }
            String oidA = String.valueOf(routeA.get("oid"));
            String oidB = String.valueOf(routeB.get("oid"));
            return oidA.equals(oidB) || oidA.startsWith(oidB + ".") || oidB.startsWith(oidA + ".");
        }
    },
    DIAMETER(DiameterProtocolServer.class) {
        @Override
        protected boolean routesOverlapInternal(Map<String, Object> routeA, Map<String, Object> routeB) {
            return toLong(routeA.get("command_code")) == toLong(routeB.get("command_code"))
                    && toLong(routeA.get("application_id")) == toLong(routeB.get("application_id"));
        }
    },
    COAP(CoapProtocolServer.class) {
        @Override
        protected boolean routesOverlapInternal(Map<String, Object> routeA, Map<String, Object> routeB) {
            return sameText(routeA.get("method"), routeB.get("method"))
                    && sameText(routeA.get("path"), routeB.get("path"));
        }
    },
    WEBSOCKET(WebSocketProtocolServer.class) {
        @Override
        protected boolean routesOverlapInternal(Map<String, Object> routeA, Map<String, Object> routeB) {
            return sameText(routeA.get("path"), routeB.get("path"));
        }
    },
    SMPP(SmppProtocolServer.class) {
        @Override
        protected boolean routesOverlapInternal(Map<String, Object> routeA, Map<String, Object> routeB) {
            return sameText(routeA.get("command_id"), routeB.get("command_id"));
        }
    },
    LDAP(LdapProtocolServer.class) {
        @Override
        protected boolean routesOverlapInternal(Map<String, Object> routeA, Map<String, Object> routeB) {
            return sameText(routeA.get("operation"), routeB.get("operation"));
        }
    },
    RADIUS(RadiusProtocolServer.class) {
        @Override
        protected boolean routesOverlapInternal(Map<String, Object> routeA, Map<String, Object> routeB) {
            return sameText(routeA.get("code"), routeB.get("code"));
        }
    };

    private final Class<? extends ProtocolServer> psClass;

    Protocol(Class<? extends ProtocolServer> psClass) {
        this.psClass = psClass;
    }

    public Class<? extends ProtocolServer> getPsClass() {
        return psClass;
    }

    public boolean routesOverlap(Map<String, Object> routeA, Map<String, Object> routeB) {
        return routeA != null && routeB != null && routesOverlapInternal(routeA, routeB);
    }

    protected abstract boolean routesOverlapInternal(Map<String, Object> routeA, Map<String, Object> routeB);

    private static boolean sameText(Object a, Object b) {
        return a != null && b != null && String.valueOf(a).equalsIgnoreCase(String.valueOf(b));
    }

    private static long toLong(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value == null) {
            return -1;
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
