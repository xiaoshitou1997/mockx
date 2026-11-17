package io.mockx.protocol.ldap;

import io.mockx.protocol.log.RequestLogSink;
import io.mockx.protocol.model.EndpointRegistry;
import io.mockx.protocol.response.EndpointResponseResolver;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.ssl.SslContext;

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
