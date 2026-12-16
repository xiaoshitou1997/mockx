package io.mockx;

import io.mockx.service.entity.enums.AvpTypeEnum;
import io.mockx.service.service.protocol.diameter.codec.AvpDictionary;
import io.mockx.service.service.protocol.diameter.codec.DiameterCodec;
import io.mockx.service.service.protocol.diameter.codec.TestAvpDefinitions;
import io.mockx.service.service.protocol.diameter.codec.DiameterMessage;
import io.netty.buffer.ByteBuf;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class DiameterDictionaryTest {

    private static final DiameterCodec CODEC = TestAvpDefinitions.codec();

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

        msg.putAvp("CC-Request-Type", 1L);

        Map<String, Object> customAvp = new LinkedHashMap<>();
        customAvp.put("code", 9999);
        customAvp.put("type", "OCTETSTRING");
        customAvp.put("value", "hello-custom");
        customAvp.put("vendor_id", 0);
        msg.putAvp("Custom-Name", customAvp);

        ByteBuf buf = CODEC.encode(msg);
        byte[] bytes = new byte[buf.readableBytes()];
        buf.readBytes(bytes);
        buf.release();

        ByteBuf in = io.netty.buffer.Unpooled.wrappedBuffer(bytes);
        DiameterMessage decoded;
        try {
            decoded = CODEC.decode(in);
        } finally {
            in.release();
        }

        assertThat(decoded.avp("Session-Id")).isEqualTo("s1");
        assertThat(((Number) decoded.avp("CC-Request-Type")).longValue()).isEqualTo(1L);
        Object custom = decoded.avp("AVP-9999");
        assertThat(custom).as("字典外 AVP code=9999 应以 AVP-<code> 形式解码").isNotNull();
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

        ByteBuf buf = CODEC.encode(msg);
        byte[] bytes = new byte[buf.readableBytes()];
        buf.readBytes(bytes);
        buf.release();

        ByteBuf in = io.netty.buffer.Unpooled.wrappedBuffer(bytes);
        DiameterMessage decoded;
        try {
            decoded = CODEC.decode(in);
        } finally {
            in.release();
        }

        assertThat(decoded.avp("AVP-462")).isEqualTo("01020304");
        Map<String, Object> decodedGrouped = (Map<String, Object>) decoded.avp("Experimental-Result");
        assertThat(decodedGrouped).isNotNull();
        assertThat(decodedGrouped.get("AVP-1032")).isEqualTo("00000001");
    }

    @Test
    void dictionaryExposesSeededDefinitions() {
        AvpDictionary dictionary = TestAvpDefinitions.dictionary();
        assertThat(dictionary.asByNameMap().size() >= 50).as("字典至少 50 条").isTrue();
        assertThat(dictionary.findByName("Session-Id")).isNotNull();
        assertThat(dictionary.findByName("CC-Request-Type")).isNotNull();
        assertThat(dictionary.findByName("Result-Code")).isNotNull();
    }

    @Test
    void constructedDictionaryIsRetrievableByNameAndCode() {
        AvpDictionary dictionary = new AvpDictionary(List.of(
                new AvpDictionary.Def("Test-Custom-AVP", 8999, 0L, AvpTypeEnum.UNSIGNED32)));
        AvpDictionary.Def def = dictionary.findByName("Test-Custom-AVP");
        assertThat(def).isNotNull();
        assertThat(def.code()).isEqualTo(8999);
        assertThat(def.type()).isEqualTo(AvpTypeEnum.UNSIGNED32);
        AvpDictionary.Def byCode = dictionary.findByCode(8999, 0L);
        assertThat(byCode).isNotNull();
        assertThat(byCode.name()).isEqualTo("Test-Custom-AVP");
    }
}
