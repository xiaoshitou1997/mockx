package io.mockx.service.service.protocol.smpp;

import io.mockx.service.service.protocol.log.RequestLogSink;
import io.mockx.service.service.protocol.model.EndpointRegistry;
import io.mockx.service.service.protocol.resolution.EndpointResponseResolver;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.ssl.SslContext;
import io.mockx.service.service.protocol.smpp.SmppChannelHandler;

import io.mockx.service.service.protocol.smpp.SmppFrameDecoder;
import io.mockx.service.service.protocol.smpp.SmppFrameEncoder;
import io.mockx.service.service.protocol.smpp.SmppSessionManager;

public class SmppChannelInitializer extends ChannelInitializer<SocketChannel> {

    private final EndpointRegistry endpointRegistry;
    private final long serverId;
    private final RequestLogSink requestLogSink;
    private final EndpointResponseResolver responseResolver;
    private final SmppSessionManager sessionManager;
    private final SslContext sslContext;

    public SmppChannelInitializer(EndpointRegistry endpointRegistry, long serverId, RequestLogSink requestLogSink,
                                  EndpointResponseResolver responseResolver, SmppSessionManager sessionManager,
                                  SslContext sslContext) {
        this.endpointRegistry = endpointRegistry;
        this.serverId = serverId;
        this.requestLogSink = requestLogSink;
        this.responseResolver = responseResolver;
        this.sessionManager = sessionManager;
        this.sslContext = sslContext;
    }

    @Override
    protected void initChannel(SocketChannel channel) {
        if (sslContext != null) {
            channel.pipeline().addLast(sslContext.newHandler(channel.alloc()));
        }
        channel.pipeline().addLast(new SmppFrameDecoder());
        channel.pipeline().addLast(new SmppFrameEncoder());
        channel.pipeline().addLast(new SmppChannelHandler(endpointRegistry, serverId, requestLogSink,
                responseResolver, sessionManager));
    }
}
