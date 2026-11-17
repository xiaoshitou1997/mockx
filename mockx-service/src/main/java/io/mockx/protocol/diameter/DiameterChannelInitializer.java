package io.mockx.protocol.diameter;

import io.mockx.protocol.model.EndpointRegistry;
import io.mockx.protocol.log.RequestLogSink;
import io.mockx.protocol.response.EndpointResponseResolver;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.ssl.SslContext;


public class DiameterChannelInitializer extends ChannelInitializer<SocketChannel> {

    private final EndpointRegistry endpointRegistry;
    private final long serverId;
    private final RequestLogSink requestLogSink;
    private final EndpointResponseResolver responseResolver;
    private final SslContext sslContext;
    private final DiameterSessionManager sessionManager;

    public DiameterChannelInitializer(EndpointRegistry endpointRegistry, long serverId, RequestLogSink requestLogSink,
                                      EndpointResponseResolver responseResolver) {
        this(endpointRegistry, serverId, requestLogSink, responseResolver, null);
    }

    public DiameterChannelInitializer(EndpointRegistry endpointRegistry, long serverId, RequestLogSink requestLogSink,
                                      EndpointResponseResolver responseResolver, SslContext sslContext) {
        this(endpointRegistry, serverId, requestLogSink, responseResolver, sslContext, null);
    }

    public DiameterChannelInitializer(EndpointRegistry endpointRegistry, long serverId, RequestLogSink requestLogSink,
                                      EndpointResponseResolver responseResolver, SslContext sslContext,
                                      DiameterSessionManager sessionManager) {
        this.endpointRegistry = endpointRegistry;
        this.serverId = serverId;
        this.requestLogSink = requestLogSink;
        this.responseResolver = responseResolver;
        this.sslContext = sslContext;
        this.sessionManager = sessionManager;
    }

    @Override
    protected void initChannel(SocketChannel ch) {
        if (sslContext != null) ch.pipeline().addLast("ssl", sslContext.newHandler(ch.alloc()));
        ch.pipeline().addLast(new LengthFieldBasedFrameDecoder(1 << 24, 1, 3, -4, 0));
        ch.pipeline().addLast(new DiameterDecoder());
        ch.pipeline().addLast(new DiameterEncoder());
        ch.pipeline().addLast(new DiameterPeerHandler(endpointRegistry, serverId, requestLogSink,
                responseResolver, sessionManager));
    }
}
