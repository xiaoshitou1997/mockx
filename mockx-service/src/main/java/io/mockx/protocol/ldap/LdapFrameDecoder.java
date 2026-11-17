package io.mockx.protocol.ldap;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.ByteToMessageDecoder;
import io.netty.handler.codec.CorruptedFrameException;

import java.util.List;

/**
 * LDAP BER 分帧:按外层 SEQUENCE 的 length 切帧,输出完整帧字节(tag+length+content)。
 */
public class LdapFrameDecoder extends ByteToMessageDecoder {

    @Override
    protected void decode(ChannelHandlerContext context, ByteBuf input, List<Object> output) {
        int frameStart = input.readerIndex();
        if (input.readableBytes() < 2) {
            return;
        }
        if ((input.readByte() & 0xFF) != LdapConstants.BER_SEQUENCE) {
            throw new CorruptedFrameException("LDAP message must start with SEQUENCE");
        }
        int length = readBerLength(input);
        if (length < 0 || length > LdapConstants.MAX_MESSAGE_LENGTH) {
            if (length > LdapConstants.MAX_MESSAGE_LENGTH) {
                throw new CorruptedFrameException("LDAP message too large: " + length);
            }
            input.readerIndex(frameStart);
            return;
        }
        int contentStart = input.readerIndex();
        if (input.readableBytes() < length) {
            input.readerIndex(frameStart);
            return;
        }
        int headerLength = contentStart - frameStart;
        byte[] frame = new byte[headerLength + length];
        input.getBytes(frameStart, frame, 0, headerLength);
        input.getBytes(contentStart, frame, headerLength, length);
        input.readerIndex(contentStart + length);
        output.add(frame);
    }

    /**
     * 读取 BER length;数据不足返回 -1,非法长度头抛 CorruptedFrameException。
     */
    private int readBerLength(ByteBuf input) {
        if (input.readableBytes() < 1) {
            return -1;
        }
        int first = input.readByte() & 0xFF;
        if (first < 0x80) {
            return first;
        }
        int byteCount = first & 0x7F;
        if (byteCount == 0 || byteCount > 4) {
            throw new CorruptedFrameException("Invalid BER length header");
        }
        if (input.readableBytes() < byteCount) {
            return -1;
        }
        int length = 0;
        for (int i = 0; i < byteCount; i++) {
            length = (length << 8) | (input.readByte() & 0xFF);
        }
        return length;
    }
}
