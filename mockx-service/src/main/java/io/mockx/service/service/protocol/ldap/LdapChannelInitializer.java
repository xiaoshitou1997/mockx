package io.mockx.service.service.protocol.ldap;

import io.mockx.service.service.protocol.log.RequestLogSink;
import io.mockx.service.service.protocol.model.EndpointRegistry;
import io.mockx.service.service.protocol.resolution.EndpointResponseResolver;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.ssl.SslContext;
import io.mockx.service.service.protocol.ldap.LdapChannelHandler;

import io.mockx.service.service.protocol.ldap.LdapFrameDecoder;
import io.mockx.service.service.protocol.ldap.LdapSessionManager;

public class LdapChannelInitializer extends ChannelInitializer<SocketChannel> {

    private final EndpointRegistry endpointRegistry;
    private final long serverId;
    private final RequestLogSink requestLogSink;
    private final EndpointResponseResolver responseResolver;
    private final SslContext sslContext;
    private final LdapSessionManager sessionManager;

    public LdapChannelInitializer(EndpointRegistry endpointRegistry, long serverId, RequestLogSink requestLogSink,
                                  EndpointResponseResolver responseResolver, SslContext sslContext,
                                  LdapSessionManager sessionManager) {
        this.endpointRegistry = endpointRegistry;
        this.serverId = serverId;
        this.requestLogSink = requestLogSink;
        this.responseResolver = responseResolver;
        this.sslContext = sslContext;
        this.sessionManager = sessionManager;
    }

    @Override
    protected void initChannel(SocketChannel channel) {
        if (sslContext != null) {
            channel.pipeline().addLast(sslContext.newHandler(channel.alloc()));
        }
        channel.pipeline().addLast(new LdapFrameDecoder());
        channel.pipeline().addLast(new LdapChannelHandler(endpointRegistry, serverId, requestLogSink,
                responseResolver, sessionManager));
    }
}
