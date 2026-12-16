package io.mockx.service.entity.enums;

import io.mockx.common.error.Localizable;
import io.mockx.common.i18n.LocaleKeys;


import java.util.Map;


public enum ProtocolEnum implements Localizable {

    HTTP {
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
    SNMP {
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
    DIAMETER {
        @Override
        protected boolean routesOverlapInternal(Map<String, Object> routeA, Map<String, Object> routeB) {
            return toLong(routeA.get("command_code")) == toLong(routeB.get("command_code"))
                    && toLong(routeA.get("application_id")) == toLong(routeB.get("application_id"));
        }
    },
    COAP {
        @Override
        protected boolean routesOverlapInternal(Map<String, Object> routeA, Map<String, Object> routeB) {
            return sameText(routeA.get("method"), routeB.get("method"))
                    && sameText(routeA.get("path"), routeB.get("path"));
        }
    },
    WEBSOCKET {
        @Override
        protected boolean routesOverlapInternal(Map<String, Object> routeA, Map<String, Object> routeB) {
            return sameText(routeA.get("path"), routeB.get("path"));
        }
    },
    SMPP {
        @Override
        protected boolean routesOverlapInternal(Map<String, Object> routeA, Map<String, Object> routeB) {
            return sameText(routeA.get("command_id"), routeB.get("command_id"));
        }
    },
    LDAP {
        @Override
        protected boolean routesOverlapInternal(Map<String, Object> routeA, Map<String, Object> routeB) {
            return sameText(routeA.get("operation"), routeB.get("operation"));
        }
    },
    RADIUS {
        @Override
        protected boolean routesOverlapInternal(Map<String, Object> routeA, Map<String, Object> routeB) {
            return sameText(routeA.get("code"), routeB.get("code"));
        }
    };

    @Override
    public String getLocaleKey() {
        return LocaleKeys.baseKey("dict", this);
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
