package io.mockx.service.service.protocol.diameter;

import io.mockx.service.service.protocol.diameter.codec.DiameterCodec;
import io.mockx.service.service.protocol.model.EndpointRegistry;
import io.mockx.service.service.protocol.log.RequestLogSink;
import io.mockx.service.service.protocol.resolution.EndpointResponseResolver;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.ssl.SslContext;

import io.mockx.service.service.protocol.diameter.DiameterDecoder;
import io.mockx.service.service.protocol.diameter.DiameterEncoder;
import io.mockx.service.service.protocol.diameter.DiameterPeerHandler;
import io.mockx.service.service.protocol.diameter.DiameterSessionManager;

public class DiameterChannelInitializer extends ChannelInitializer<SocketChannel> {

    private final EndpointRegistry endpointRegistry;
    private final long serverId;
    private final RequestLogSink requestLogSink;
    private final EndpointResponseResolver responseResolver;
    private final SslContext sslContext;
    private final DiameterSessionManager sessionManager;
    private final DiameterCodec codec;

    public DiameterChannelInitializer(EndpointRegistry endpointRegistry, long serverId, RequestLogSink requestLogSink,
                                      EndpointResponseResolver responseResolver, SslContext sslContext,
                                      DiameterSessionManager sessionManager, DiameterCodec codec) {
        this.endpointRegistry = endpointRegistry;
        this.serverId = serverId;
        this.requestLogSink = requestLogSink;
        this.responseResolver = responseResolver;
        this.sslContext = sslContext;
        this.sessionManager = sessionManager;
        this.codec = codec;
    }

    @Override
    protected void initChannel(SocketChannel ch) {
        if (sslContext != null) {
            ch.pipeline().addLast("ssl", sslContext.newHandler(ch.alloc()));
        }
        ch.pipeline().addLast(new LengthFieldBasedFrameDecoder(1 << 24, 1, 3, -4, 0));
        ch.pipeline().addLast(new DiameterDecoder(codec));
        ch.pipeline().addLast(new DiameterEncoder(codec));
        ch.pipeline().addLast(new DiameterPeerHandler(endpointRegistry, serverId, requestLogSink,
                responseResolver, sessionManager));
    }
}
