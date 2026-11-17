package io.mockx.protocol.fault;

import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;

import java.util.concurrent.ThreadLocalRandom;

/**
 * 面向 Netty channel 的协议级故障注入动作。
 * <p>
 * 除 HTTP（已有完整 {@code HttpEndpointHandler.applyFault}）外，所有基于 Netty 长连接的协议
 * （WebSocket / SSE / Diameter）共享此实现，实现故障类型的差异化表现：
 * <ul>
 *   <li>{@code RANDOM_DATA_THEN_CLOSE} / {@code MALFORMED_RESPONSE_CHUNK}：先写入随机垃圾字节，再关闭连接</li>
 *   <li>{@code EMPTY_RESPONSE} / {@code CONNECTION_RESET_BY_PEER}：直接关闭连接（对端收不到有效业务数据）</li>
 * </ul>
 */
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
