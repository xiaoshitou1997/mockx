package io.mockx.service.service.protocol.diameter;

import io.mockx.service.service.protocol.diameter.codec.DiameterCodec;
import io.mockx.service.service.protocol.diameter.codec.DiameterMessage;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToMessageEncoder;

import java.util.List;


public class DiameterEncoder extends MessageToMessageEncoder<DiameterMessage> {

    private final DiameterCodec codec;

    public DiameterEncoder(DiameterCodec codec) {
        this.codec = codec;
    }

    @Override
    protected void encode(ChannelHandlerContext ctx, DiameterMessage message, List<Object> out) {
        out.add(codec.encode(message));
    }
}
