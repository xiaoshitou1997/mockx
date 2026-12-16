package io.mockx.service.service.protocol.fault;

import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;

import java.util.concurrent.ThreadLocalRandom;

import io.mockx.service.service.protocol.fault.FaultInjection;

public final class FaultActions {

    private FaultActions() {
    }

    public static void applyNettyFault(ChannelHandlerContext ctx, String fault) {
        if (fault == null) {
            return;
        }
        switch (fault) {
            case FaultInjection.FAULT_RANDOM_DATA_THEN_CLOSE:
            case FaultInjection.FAULT_MALFORMED_RESPONSE_CHUNK: {
                byte[] garbage = new byte[64];
                ThreadLocalRandom.current().nextBytes(garbage);
                ctx.writeAndFlush(Unpooled.wrappedBuffer(garbage))
                        .addListener(ChannelFutureListener.CLOSE);
                break;
            }
            default:
                ctx.close();
        }
    }
}
