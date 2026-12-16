package io.mockx.service.service.protocol.ldap;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.CorruptedFrameException;
import io.netty.handler.codec.DecoderException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.fail;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import io.mockx.service.service.protocol.ldap.BerWriter;
import io.mockx.service.service.protocol.ldap.LdapFrameDecoder;
import io.mockx.service.service.protocol.ldap.LdapProtocol;

class LdapFrameDecoderTest {

    @Test
    void completeFrameEmitsOnce() {
        EmbeddedChannel channel = new EmbeddedChannel(new LdapFrameDecoder());
        byte[] frame = validBindFrame();
        channel.writeInbound(Unpooled.wrappedBuffer(frame));
        byte[] decoded = channel.readInbound();
        assertThat(decoded).containsExactly(frame);
        channel.finishAndReleaseAll();
    }

    @Test
    void partialThenCompleteFrameEmitsOnce() {
        EmbeddedChannel channel = new EmbeddedChannel(new LdapFrameDecoder());
        byte[] frame = validBindFrame();
        channel.writeInbound(Unpooled.wrappedBuffer(frame, 0, 4));
        assertThat((Object) channel.readInbound()).isNull();
        channel.writeInbound(Unpooled.wrappedBuffer(frame, 4, frame.length - 4));
        byte[] decoded = channel.readInbound();
        assertThat(decoded).containsExactly(frame);
        channel.finishAndReleaseAll();
    }

    @Test
    void partialMultiByteLengthWaitsForMore() {
        EmbeddedChannel channel = new EmbeddedChannel(new LdapFrameDecoder());
        ByteBuf first = Unpooled.buffer();
        first.writeByte(0x30);
        first.writeByte((byte) 0x82);
        first.writeByte(0x00);
        channel.writeInbound(first);
        assertThat((Object) channel.readInbound()).isNull();
        channel.finishAndReleaseAll();
    }

    @Test
    void nonSequenceFirstByteRejected() {
        EmbeddedChannel channel = new EmbeddedChannel(new LdapFrameDecoder());
        ByteBuf bad = Unpooled.wrappedBuffer(new byte[]{0x31, 0x00});
        try {
            channel.writeInbound(bad);
            fail("expected CorruptedFrameException");
        } catch (DecoderException e) {
        }
        channel.finishAndReleaseAll();
    }

    @Test
    void oversizedLengthRejected() {
        EmbeddedChannel channel = new EmbeddedChannel(new LdapFrameDecoder());
        ByteBuf bad = Unpooled.buffer();
        bad.writeByte(0x30);
        bad.writeByte((byte) 0x83);
        bad.writeByte(0x10);
        bad.writeByte(0x00);
        bad.writeByte(0x01);
        assertThatThrownBy(() -> channel.writeInbound(bad)).isInstanceOf(DecoderException.class);
        channel.finishAndReleaseAll();
    }

    @Test
    void invalidLongFormLengthRejected() {
        EmbeddedChannel channel = new EmbeddedChannel(new LdapFrameDecoder());
        ByteBuf bad = Unpooled.buffer();
        bad.writeByte(0x30);
        bad.writeByte((byte) 0x85);
        bad.writeByte(0x01);
        bad.writeByte(0x02);
        bad.writeByte(0x03);
        bad.writeByte(0x04);
        bad.writeByte(0x05);
        try {
            channel.writeInbound(bad);
            channel.checkException();
            channel.finishAndReleaseAll();
            fail("expected CorruptedFrameException");
        } catch (Throwable expected) {
        }
    }

    private byte[] validBindFrame() {
        BerWriter bind = new BerWriter();
        BerWriter op = new BerWriter();
        op.writeInteger(LdapProtocol.BER_INTEGER, 3);
        op.writeOctetString("cn=admin");
        op.writeRaw(LdapProtocol.BER_SIMPLE_AUTH_TAG, "secret".getBytes(StandardCharsets.UTF_8));
        bind.writeInteger(LdapProtocol.BER_INTEGER, 1);
        bind.writeRaw(LdapProtocol.BIND_REQUEST, op.toByteArray());
        BerWriter outer = new BerWriter();
        outer.writeTag(LdapProtocol.BER_SEQUENCE);
        outer.writeLengthAndBytes(bind.toByteArray());
        return outer.toByteArray();
    }
}
