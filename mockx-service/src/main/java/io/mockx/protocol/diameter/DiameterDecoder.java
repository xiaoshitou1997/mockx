package io.mockx.protocol.diameter;

import io.mockx.protocol.diameter.codec.DiameterCodec;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToMessageDecoder;

import java.util.List;

public class DiameterDecoder extends MessageToMessageDecoder<ByteBuf> {
    @Override
    protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {
        out.add(DiameterCodec.decode(in.duplicate()));
    }
}
