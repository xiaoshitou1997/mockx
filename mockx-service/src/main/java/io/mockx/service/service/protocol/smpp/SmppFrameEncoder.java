package io.mockx.service.service.protocol.smpp;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToByteEncoder;

import io.mockx.service.service.protocol.smpp.SmppPdu;
import io.mockx.service.service.protocol.smpp.SmppProtocol;

public class SmppFrameEncoder extends MessageToByteEncoder<SmppPdu> {

    @Override
    protected void encode(ChannelHandlerContext context, SmppPdu message, ByteBuf output) {
        byte[] body = message.getBody() == null ? new byte[0] : message.getBody();
        output.writeInt(SmppProtocol.HEADER_LENGTH + body.length);
        output.writeInt(message.getCommandId());
        output.writeInt(message.getCommandStatus());
        output.writeInt(message.getSequenceNumber());
        output.writeBytes(body);
    }
}
