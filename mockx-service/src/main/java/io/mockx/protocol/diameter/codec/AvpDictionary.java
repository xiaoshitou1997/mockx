package io.mockx.protocol.diameter.codec;

import java.util.Objects;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * V1 AVP 字典（约 50 条），提供 name/code 双向查找。未登记的 AVP 按 OctetString 兜底处理。
 */
public final class AvpDictionary {

    public static final class Def {
        private final String name;
        private final int code;
        private final long vendorId;
        private final AvpType type;

        public Def(String name, int code, long vendorId, AvpType type) {
            this.name = name;
            this.code = code;
            this.vendorId = vendorId;
            this.type = type;
        }

        public String name() {
            return name;
        }

        public int code() {
            return code;
        }

        public long vendorId() {
            return vendorId;
        }

        public AvpType type() {
            return type;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Def)) return false;
            Def def = (Def) o;
            return code == def.code && vendorId == def.vendorId
                    && Objects.equals(name, def.name) && type == def.type;
        }

        @Override
        public int hashCode() {
            return Objects.hash(name, code, vendorId, type);
        }

        @Override
        public String toString() {
            return "Def[name=" + name + ", code=" + code + ", vendorId=" + vendorId + ", type=" + type + "]";
        }
    }

    private static final Map<String, Def> BY_NAME = new HashMap<>();
    private static final Map<Long, Def> BY_CODE = new HashMap<>();

    private AvpDictionary() {
    }

    private static void reg(String name, int code, AvpType type) {
        reg(name, code, 0L, type);
    }

    private static void reg(String name, int code, long vendorId, AvpType type) {
        Def def = new Def(name, code, vendorId, type);
        BY_NAME.put(name, def);
        BY_CODE.put(key(code, vendorId), def);
    }

    private static long key(int code, long vendorId) {
        return (vendorId << 32) | (code & 0xFFFFFFFFL);
    }

    public static Def byName(String name) {
        return BY_NAME.get(name);
    }

    public static Def byCode(int code, long vendorId) {
        return BY_CODE.get(key(code, vendorId));
    }

    /**
     * 运行时注册自定义 AVP 定义（覆盖同 name/code 的已有条目）。
     * 用于通过管理 API 扩展字典，支持非标/厂商私有 AVP。
     */
    public static synchronized void register(String name, int code, long vendorId, AvpType type) {
        reg(name, code, vendorId, type);
    }

    /**
     * 返回字典中所有 AVP 的不可变快照,按 code 升序。
     */
    public static List<Def> all() {
        List<Def> list = new ArrayList<>(BY_CODE.values());
        list.sort((a, b) -> {
            int c = Integer.compare(a.code, b.code);
            return c != 0 ? c : Long.compare(a.vendorId, b.vendorId);
        });
        return Collections.unmodifiableList(list);
    }

    static {
        // 基础协议 AVP
        reg("User-Name", 1, AvpType.UTF8STRING);
        reg("NAS-IP-Address", 4, AvpType.ADDRESS);
        reg("Framed-IP-Address", 8, AvpType.OCTETSTRING);
        reg("Called-Station-Id", 30, AvpType.UTF8STRING);
        reg("Calling-Station-Id", 31, AvpType.UTF8STRING);
        reg("Event-Timestamp", 55, AvpType.TIME);
        reg("Host-IP-Address", 257, AvpType.ADDRESS);
        reg("Auth-Application-Id", 258, AvpType.UNSIGNED32);
        reg("Acct-Application-Id", 259, AvpType.UNSIGNED32);
        reg("Vendor-Specific-Application-Id", 260, AvpType.GROUPED);
        reg("Redirect-Host-Usage", 261, AvpType.ENUMERATED);
        reg("Session-Id", 263, AvpType.UTF8STRING);
        reg("Origin-Host", 264, AvpType.IDENTITY);
        reg("Supported-Vendor-Id", 265, AvpType.UNSIGNED32);
        reg("Vendor-Id", 266, AvpType.UNSIGNED32);
        reg("Firmware-Revision", 267, AvpType.UNSIGNED32);
        reg("Result-Code", 268, AvpType.UNSIGNED32);
        reg("Product-Name", 269, AvpType.UTF8STRING);
        reg("Session-Binding", 270, AvpType.UNSIGNED32);
        reg("Disconnect-Cause", 273, AvpType.ENUMERATED);
        reg("Auth-Session-State", 277, AvpType.ENUMERATED);
        reg("Origin-State-Id", 278, AvpType.UNSIGNED32);
        reg("Failed-AVP", 279, AvpType.GROUPED);
        reg("Error-Message", 281, AvpType.UTF8STRING);
        reg("Route-Record", 282, AvpType.IDENTITY);
        reg("Destination-Realm", 283, AvpType.IDENTITY);
        reg("Re-Auth-Request-Type", 285, AvpType.ENUMERATED);
        reg("Destination-Host", 293, AvpType.IDENTITY);
        reg("Termination-Cause", 295, AvpType.ENUMERATED);
        reg("Origin-Realm", 296, AvpType.IDENTITY);
        reg("Experimental-Result", 297, AvpType.GROUPED);
        reg("Experimental-Result-Code", 298, AvpType.UNSIGNED32);
        reg("Inband-Security-Id", 299, AvpType.UNSIGNED32);

        // Credit-Control 常用 AVP（RFC 4006）
        reg("CC-Correlation-Id", 411, AvpType.OCTETSTRING);
        reg("CC-Input-Octets", 412, AvpType.UNSIGNED64);
        reg("CC-Money", 413, AvpType.GROUPED);
        reg("CC-Output-Octets", 414, AvpType.UNSIGNED64);
        reg("CC-Request-Number", 415, AvpType.UNSIGNED32);
        reg("CC-Request-Type", 416, AvpType.ENUMERATED);
        reg("CC-Service-Specific-Units", 417, AvpType.UNSIGNED64);
        reg("CC-Session-Failover", 418, AvpType.ENUMERATED);
        reg("CC-Time", 420, AvpType.UNSIGNED32);
        reg("CC-Total-Octets", 421, AvpType.UNSIGNED64);
        reg("Granted-Service-Unit", 431, AvpType.GROUPED);
        reg("Rating-Group", 432, AvpType.UNSIGNED32);
        reg("Requested-Service-Unit", 437, AvpType.GROUPED);
        reg("Service-Identifier", 439, AvpType.UNSIGNED32);
        reg("Subscription-Id", 443, AvpType.GROUPED);
        reg("Subscription-Id-Data", 444, AvpType.UTF8STRING);
        reg("Used-Service-Unit", 446, AvpType.GROUPED);
        reg("Validity-Time", 448, AvpType.UNSIGNED32);
        reg("Final-Unit-Action", 449, AvpType.ENUMERATED);
        reg("Subscription-Id-Type", 450, AvpType.ENUMERATED);
        reg("Multiple-Services-Credit-Control", 456, AvpType.GROUPED);
        reg("Service-Context-Id", 461, AvpType.UTF8STRING);
        reg("Final-Unit-Indication", 430, AvpType.GROUPED);
    }
}
