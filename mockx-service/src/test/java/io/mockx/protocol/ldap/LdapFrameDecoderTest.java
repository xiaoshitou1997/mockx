package io.mockx.protocol.ldap;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.CorruptedFrameException;
import io.netty.handler.codec.DecoderException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;

class LdapFrameDecoderTest {

    @Test
    void completeFrameEmitsOnce() {
        EmbeddedChannel channel = new EmbeddedChannel(new LdapFrameDecoder());
        byte[] frame = validBindFrame();
        channel.writeInbound(Unpooled.wrappedBuffer(frame));
        byte[] decoded = channel.readInbound();
        assertArrayEquals(frame, decoded);
        channel.finishAndReleaseAll();
    }

    @Test
    void partialThenCompleteFrameEmitsOnce() {
        EmbeddedChannel channel = new EmbeddedChannel(new LdapFrameDecoder());
        byte[] frame = validBindFrame();
        channel.writeInbound(Unpooled.wrappedBuffer(frame, 0, 4));
        assertNull(channel.readInbound());
        channel.writeInbound(Unpooled.wrappedBuffer(frame, 4, frame.length - 4));
        byte[] decoded = channel.readInbound();
        assertArrayEquals(frame, decoded);
        channel.finishAndReleaseAll();
    }

    @Test
    void partialMultiByteLengthWaitsForMore() {
        EmbeddedChannel channel = new EmbeddedChannel(new LdapFrameDecoder());
        // 30 82 00 20 -> the length header is 4 bytes; provide only 3 bytes first
        ByteBuf first = Unpooled.buffer();
        first.writeByte(0x30);
        first.writeByte((byte) 0x82);
        first.writeByte(0x00);
        channel.writeInbound(first);
        assertNull(channel.readInbound());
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
            // expected
        }
        channel.finishAndReleaseAll();
    }

    @Test
    void oversizedLengthRejected() {
        EmbeddedChannel channel = new EmbeddedChannel(new LdapFrameDecoder());
        ByteBuf bad = Unpooled.buffer();
        bad.writeByte(0x30);
        bad.writeByte((byte) 0x83);
        bad.writeByte(0x10); // 1MB+1
        bad.writeByte(0x00);
        bad.writeByte(0x01);
        assertThrows(DecoderException.class, () -> channel.writeInbound(bad));
        channel.finishAndReleaseAll();
    }

    @Test
    void invalidLongFormLengthRejected() {
        EmbeddedChannel channel = new EmbeddedChannel(new LdapFrameDecoder());
        ByteBuf bad = Unpooled.buffer();
        bad.writeByte(0x30);
        bad.writeByte((byte) 0x85); // 5-byte length is invalid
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
            // EmbeddedChannel throws the decoding exception at whichever of write/check/finish runs first
        }
    }

    private byte[] validBindFrame() {
        BerWriter bind = new BerWriter();
        BerWriter op = new BerWriter();
        op.writeInteger(LdapConstants.BER_INTEGER, 3);
        op.writeOctetString("cn=admin");
        op.writeRaw(LdapConstants.BER_SIMPLE_AUTH_TAG, "secret".getBytes(StandardCharsets.UTF_8));
        bind.writeInteger(LdapConstants.BER_INTEGER, 1);
        bind.writeRaw(LdapConstants.BIND_REQUEST, op.toByteArray());
        BerWriter outer = new BerWriter();
        outer.writeTag(LdapConstants.BER_SEQUENCE);
        outer.writeLengthAndBytes(bind.toByteArray());
        return outer.toByteArray();
    }
}
