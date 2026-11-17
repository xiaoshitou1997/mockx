package io.mockx.protocol.smpp;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.CorruptedFrameException;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SmppCodecTest {

    @Test
    void frameCodecSupportsFragmentedPdu() {
        EmbeddedChannel encoder = new EmbeddedChannel(new SmppFrameEncoder());
        SmppPdu request = SmppTestPdus.submit(7, "1000", "13800138000", "hello");
        assertTrue(encoder.writeOutbound(request));
        ByteBuf encoded = encoder.readOutbound();

        EmbeddedChannel decoder = new EmbeddedChannel(new SmppFrameDecoder());
        assertFalse(decoder.writeInbound(encoded.readRetainedSlice(8)));
        assertTrue(decoder.writeInbound(encoded.readRetainedSlice(encoded.readableBytes())));
        SmppPdu decoded = decoder.readInbound();

        assertEquals(SmppConstants.SUBMIT_SM, decoded.getCommandId());
        assertEquals(7, decoded.getSequenceNumber());
        assertEquals("hello", SmppMessageCodec.decode(decoded).get("short_message"));
        encoded.release();
        encoder.finishAndReleaseAll();
        decoder.finishAndReleaseAll();
    }

    @Test
    void decoderRejectsInvalidLength() {
        EmbeddedChannel channel = new EmbeddedChannel(new SmppFrameDecoder());
        ByteBuf input = Unpooled.buffer().writeInt(12).writeZero(12);
        assertThrows(CorruptedFrameException.class, () -> channel.writeInbound(input));
        channel.finishAndReleaseAll();
    }

    @Test
    void submitDecoderExposesAddressesMessageAndTlv() {
        Map<String, Object> fields = SmppMessageCodec.decode(
                SmppTestPdus.submit(9, "1069", "13800138000", "status"));

        assertEquals("submit_sm", fields.get("command_id"));
        assertEquals("1069", fields.get("source_addr"));
        assertEquals("13800138000", fields.get("destination_addr"));
        assertEquals("status", fields.get("short_message"));
        assertEquals("abc", map(fields.get("tlvs")).get("receipted_message_id"));
    }

    @Test
    void deliveryEncoderSupportsUnicodeAndTlvs() {
        Map<String, Object> delivery = values("source_addr", "1069", "destination_addr", "13800138000",
                "data_coding", 8, "short_message", "测试", "tlvs", values("message_state", 2));
        SmppPdu pdu = new SmppPdu(SmppConstants.DELIVER_SM, 0, 10,
                SmppMessageCodec.deliverBody(delivery));

        Map<String, Object> decoded = SmppMessageCodec.decode(pdu);
        assertEquals("测试", decoded.get("short_message"));
        assertEquals(2, map(decoded.get("tlvs")).get("message_state"));
    }

    @Test
    void namedAndNumericStatusesAreAccepted() {
        assertEquals(SmppConstants.ESME_RINVSYSID, SmppConstants.status("ESME_RINVSYSID", 0));
        assertEquals(15, SmppConstants.status("0x0F", 0));
        assertEquals(7, SmppConstants.status("bad", 7));
        assertEquals(SmppConstants.SUBMIT_SM, SmppConstants.commandId("SUBMIT_SM"));
        assertTrue(SmppConstants.isResponse(SmppConstants.responseId(SmppConstants.SUBMIT_SM)));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> map(Object value) {
        return (Map<String, Object>) value;
    }

    private Map<String, Object> values(Object... values) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) result.put((String) values[i], values[i + 1]);
        return result;
    }
}
