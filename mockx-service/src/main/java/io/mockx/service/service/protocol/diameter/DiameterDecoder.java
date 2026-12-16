package io.mockx.service.service.protocol.diameter;

import io.mockx.service.service.protocol.diameter.codec.DiameterCodec;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToMessageDecoder;

import java.util.List;


public class DiameterDecoder extends MessageToMessageDecoder<ByteBuf> {

    private final DiameterCodec codec;

    public DiameterDecoder(DiameterCodec codec) {
        this.codec = codec;
    }

    @Override
    protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {
        out.add(codec.decode(in.duplicate()));
    }
}
