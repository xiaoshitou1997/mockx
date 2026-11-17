package io.mockx;

import io.mockx.protocol.diameter.codec.AvpDictionary;
import io.mockx.protocol.diameter.codec.AvpType;
import io.mockx.protocol.diameter.codec.DiameterCodec;
import io.mockx.protocol.diameter.codec.DiameterMessage;
import io.netty.buffer.ByteBuf;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
/**
 * 验证 DIAMETER 字典外 AVP 的显式声明能正确编解码往返,以及字典端点能列出全部 AVP。
 */
class DiameterDictionaryTest {

    @Test
    @SuppressWarnings("unchecked")
    void declaredAvpOutsideDictionaryRoundTrip() {
        DiameterMessage msg = new DiameterMessage();
        msg.setRequest(true);
        msg.setCommandCode(999);
        msg.setApplicationId(0);
        msg.setHopByHopId(1);
        msg.setEndToEndId(2);
        msg.putAvp("Session-Id", "s1");

        // 字典内 AVP:确保不被字典外逻辑影响
        msg.putAvp("CC-Request-Type", 1L);

        // 字典外 AVP:显式声明 code/type/value/vendor_id
        Map<String, Object> customAvp = new LinkedHashMap<>();
        customAvp.put("code", 9999);
        customAvp.put("type", "OCTETSTRING");
        customAvp.put("value", "hello-custom");
        customAvp.put("vendor_id", 0);
        msg.putAvp("Custom-Name", customAvp);

        ByteBuf buf = DiameterCodec.encode(msg);
        byte[] bytes = new byte[buf.readableBytes()];
        buf.readBytes(bytes);
        buf.release();

        ByteBuf in = io.netty.buffer.Unpooled.wrappedBuffer(bytes);
        DiameterMessage decoded;
        try {
            decoded = DiameterCodec.decode(in);
        } finally {
            in.release();
        }

        // 字典内 AVP 正常按 name 解码
        assertEquals("s1", decoded.avp("Session-Id"));
        assertEquals(1L, ((Number) decoded.avp("CC-Request-Type")).longValue());
        // 字典外 AVP:decode 时按 byCode 找不到,落到 AVP-<code> + hex
        Object custom = decoded.avp("AVP-9999");
        assertNotNull(custom, "字典外 AVP code=9999 应以 AVP-<code> 形式解码");
    }

    @Test
    @SuppressWarnings("unchecked")
    void declaredAvpSupportsBinaryVendorAndGroupedValues() {
        DiameterMessage msg = new DiameterMessage();
        msg.setRequest(false);
        msg.setCommandCode(268);
        msg.setApplicationId(16777264L);
        msg.setHopByHopId(10);
        msg.setEndToEndId(11);

        Map<String, Object> binary = new LinkedHashMap<>();
        binary.put("code", 462);
        binary.put("type", "OCTETSTRING");
        binary.put("value_base64", "AQIDBA==");
        binary.put("mandatory", true);
        msg.putAvp("Binary-Declared", binary);

        Map<String, Object> vendor = new LinkedHashMap<>();
        vendor.put("code", 1032);
        vendor.put("vendor_id", 10415);
        vendor.put("type", "UNSIGNED32");
        vendor.put("value", 1);
        vendor.put("protected", true);

        msg.putAvp("Experimental-Result", Collections.singletonMap("Vendor-Declared", vendor));

        ByteBuf buf = DiameterCodec.encode(msg);
        byte[] bytes = new byte[buf.readableBytes()];
        buf.readBytes(bytes);
        buf.release();

        ByteBuf in = io.netty.buffer.Unpooled.wrappedBuffer(bytes);
        DiameterMessage decoded;
        try {
            decoded = DiameterCodec.decode(in);
        } finally {
            in.release();
        }

        assertEquals("01020304", decoded.avp("AVP-462"));
        Map<String, Object> decodedGrouped = (Map<String, Object>) decoded.avp("Experimental-Result");
        assertNotNull(decodedGrouped);
        assertEquals("00000001", decodedGrouped.get("AVP-1032"));
    }

    @Test
    void dictionaryExposesAll() {
        List<AvpDictionary.Def> all = AvpDictionary.all();
        assertNotNull(all);
        assertTrue(all.size() >= 50, "字典至少 50 条,实际=" + all.size());
        // 按 code 升序
        for (int i = 1; i < all.size(); i++) {
            assertTrue(all.get(i - 1).code() <= all.get(i).code(),
                    "字典应按 code 升序");
        }
        // 至少包含几个已知 AVP
        assertNotNull(AvpDictionary.byName("Session-Id"));
        assertNotNull(AvpDictionary.byName("CC-Request-Type"));
        assertNotNull(AvpDictionary.byName("Result-Code"));
    }

    @Test
    void runtimeRegisteredAvpIsRetrievable() {
        AvpDictionary.register("Test-Custom-AVP", 8999, 0L, AvpType.UNSIGNED32);
        AvpDictionary.Def def = AvpDictionary.byName("Test-Custom-AVP");
        assertNotNull(def);
        assertEquals(8999, def.code());
        assertEquals(AvpType.UNSIGNED32, def.type());
        AvpDictionary.Def byCode = AvpDictionary.byCode(8999, 0L);
        assertNotNull(byCode);
        assertEquals("Test-Custom-AVP", byCode.name());
    }
}
