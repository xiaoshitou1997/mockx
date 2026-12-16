package io.mockx.service.service.protocol.smpp;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.ByteToMessageDecoder;
import io.netty.handler.codec.CorruptedFrameException;

import java.util.List;

import io.mockx.service.service.protocol.smpp.SmppPdu;
import io.mockx.service.service.protocol.smpp.SmppProtocol;

public class SmppFrameDecoder extends ByteToMessageDecoder {

    @Override
    protected void decode(ChannelHandlerContext context, ByteBuf input, List<Object> output) {
        if (input.readableBytes() < SmppProtocol.HEADER_LENGTH) {
            return;
        }
        input.markReaderIndex();
        int length = input.readInt();
        if (length < SmppProtocol.HEADER_LENGTH || length > SmppProtocol.MAX_PDU_LENGTH) {
            throw new CorruptedFrameException("Invalid SMPP PDU length: " + length);
        }
        if (input.readableBytes() < length - Integer.BYTES) {
            input.resetReaderIndex();
            return;
        }
        int commandId = input.readInt();
        int commandStatus = input.readInt();
        int sequenceNumber = input.readInt();
        byte[] body = new byte[length - SmppProtocol.HEADER_LENGTH];
        input.readBytes(body);
        output.add(new SmppPdu(commandId, commandStatus, sequenceNumber, body));
    }
}
