package io.mockx.service.service.protocol.smpp;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.CorruptedFrameException;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import io.mockx.service.service.protocol.smpp.SmppFrameDecoder;
import io.mockx.service.service.protocol.smpp.SmppFrameEncoder;
import io.mockx.service.service.protocol.smpp.SmppMessageCodec;
import io.mockx.service.service.protocol.smpp.SmppPdu;
import io.mockx.service.service.protocol.smpp.SmppProtocol;

class SmppCodecTest {

    @Test
    void frameCodecSupportsFragmentedPdu() {
        EmbeddedChannel encoder = new EmbeddedChannel(new SmppFrameEncoder());
        SmppPdu request = SmppTestPdus.submit(7, "1000", "13800138000", "hello");
        assertThat(encoder.writeOutbound(request)).isTrue();
        ByteBuf encoded = encoder.readOutbound();

        EmbeddedChannel decoder = new EmbeddedChannel(new SmppFrameDecoder());
        assertThat(decoder.writeInbound(encoded.readRetainedSlice(8))).isFalse();
        assertThat(decoder.writeInbound(encoded.readRetainedSlice(encoded.readableBytes()))).isTrue();
        SmppPdu decoded = decoder.readInbound();

        assertThat(decoded.getCommandId()).isEqualTo(SmppProtocol.SUBMIT_SM);
        assertThat(decoded.getSequenceNumber()).isEqualTo(7);
        assertThat(SmppMessageCodec.decode(decoded).get("short_message")).isEqualTo("hello");
        encoded.release();
        encoder.finishAndReleaseAll();
        decoder.finishAndReleaseAll();
    }

    @Test
    void decoderRejectsInvalidLength() {
        EmbeddedChannel channel = new EmbeddedChannel(new SmppFrameDecoder());
        ByteBuf input = Unpooled.buffer().writeInt(12).writeZero(12);
        assertThatThrownBy(() -> channel.writeInbound(input)).isInstanceOf(CorruptedFrameException.class);
        channel.finishAndReleaseAll();
    }

    @Test
    void submitDecoderExposesAddressesMessageAndTlv() {
        Map<String, Object> fields = SmppMessageCodec.decode(
                SmppTestPdus.submit(9, "1069", "13800138000", "status"));

        assertThat(fields.get("command_id")).isEqualTo("submit_sm");
        assertThat(fields.get("source_addr")).isEqualTo("1069");
        assertThat(fields.get("destination_addr")).isEqualTo("13800138000");
        assertThat(fields.get("short_message")).isEqualTo("status");
        assertThat(map(fields.get("tlvs")).get("receipted_message_id")).isEqualTo("abc");
    }

    @Test
    void deliveryEncoderSupportsUnicodeAndTlvs() {
        Map<String, Object> delivery = values("source_addr", "1069", "destination_addr", "13800138000",
                "data_coding", 8, "short_message", "测试", "tlvs", values("message_state", 2));
        SmppPdu pdu = new SmppPdu(SmppProtocol.DELIVER_SM, 0, 10,
                SmppMessageCodec.deliverBody(delivery));

        Map<String, Object> decoded = SmppMessageCodec.decode(pdu);
        assertThat(decoded.get("short_message")).isEqualTo("测试");
        assertThat(map(decoded.get("tlvs")).get("message_state")).isEqualTo(2);
    }

    @Test
    void namedAndNumericStatusesAreAccepted() {
        assertThat(SmppProtocol.status("ESME_RINVSYSID", 0)).isEqualTo(SmppProtocol.ESME_RINVSYSID);
        assertThat(SmppProtocol.status("0x0F", 0)).isEqualTo(15);
        assertThat(SmppProtocol.commandId("SUBMIT_SM")).isEqualTo(SmppProtocol.SUBMIT_SM);
        assertThat(SmppProtocol.isResponse(SmppProtocol.responseId(SmppProtocol.SUBMIT_SM))).isTrue();
    }

    @Test
    void statusRejectsUnknownName() {
        assertThatThrownBy(() -> SmppProtocol.status("bad", 7))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SMPP command status could not be parsed");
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
