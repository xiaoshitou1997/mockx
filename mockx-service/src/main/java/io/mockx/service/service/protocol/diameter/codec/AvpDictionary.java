package io.mockx.service.service.protocol.diameter.codec;

import io.mockx.service.entity.enums.AvpTypeEnum;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;


public final class AvpDictionary {

    public static final class Def {
        private final String name;
        private final int code;
        private final long vendorId;
        private final AvpTypeEnum type;

        public Def(String name, int code, long vendorId, AvpTypeEnum type) {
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

        public AvpTypeEnum type() {
            return type;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof Def)) {
                return false;
            }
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

    private final Map<String, Def> byName = new ConcurrentHashMap<>();
    private final Map<Long, Def> byCode = new ConcurrentHashMap<>();

    public AvpDictionary(Iterable<Def> definitions) {
        for (Def def : definitions) {
            byName.put(def.name(), def);
            byCode.put(key(def.code(), def.vendorId()), def);
        }
    }

    private static long key(int code, long vendorId) {
        return (vendorId << 32) | (code & 0xFFFFFFFFL);
    }

    public Def findByName(String name) {
        return byName.get(name);
    }

    public Def findByCode(int code, long vendorId) {
        return byCode.get(key(code, vendorId));
    }

    public Map<String, Def> asByNameMap() {
        return Collections.unmodifiableMap(byName);
    }
}