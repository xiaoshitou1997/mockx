package io.mockx.service.service.protocol.fault;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.service.protocol.fault.FaultActions;
import io.mockx.service.service.protocol.fault.FaultInjection;

class FaultActionsTest {

    @Test
    void nullFaultDoesNothing() {
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
        FaultActions.applyNettyFault(ctx, null);
        verify(ctx, never()).close();
        verify(ctx, never()).writeAndFlush(any());
    }

    @Test
    void connectionResetClosesChannel() {
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
        FaultActions.applyNettyFault(ctx, FaultInjection.FAULT_CONNECTION_RESET_BY_PEER);
        verify(ctx).close();
        verify(ctx, never()).writeAndFlush(any());
    }

    @Test
    void emptyResponseClosesChannel() {
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
        FaultActions.applyNettyFault(ctx, FaultInjection.FAULT_EMPTY_RESPONSE);
        verify(ctx).close();
        verify(ctx, never()).writeAndFlush(any());
    }

    @Test
    void randomDataWritesGarbageThenCloses() {
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
        ChannelPromise promise = mock(ChannelPromise.class);
        when(ctx.writeAndFlush(any(ByteBuf.class))).thenReturn(promise);

        FaultActions.applyNettyFault(ctx, FaultInjection.FAULT_RANDOM_DATA_THEN_CLOSE);

        ArgumentCaptor<ByteBuf> captor = ArgumentCaptor.forClass(ByteBuf.class);
        verify(ctx).writeAndFlush(captor.capture());
        assertThat(captor.getValue().readableBytes()).isEqualTo(64);
    }

    @Test
    void malformedResponseWritesGarbageThenCloses() {
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
        ChannelPromise promise = mock(ChannelPromise.class);
        when(ctx.writeAndFlush(any(ByteBuf.class))).thenReturn(promise);

        FaultActions.applyNettyFault(ctx, FaultInjection.FAULT_MALFORMED_RESPONSE_CHUNK);

        ArgumentCaptor<ByteBuf> captor = ArgumentCaptor.forClass(ByteBuf.class);
        verify(ctx).writeAndFlush(captor.capture());
        assertThat(captor.getValue().readableBytes()).isEqualTo(64);
    }
}
