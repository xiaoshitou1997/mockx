package io.mockx.service.service.protocol.http;

import io.mockx.service.service.protocol.model.EndpointRegistry;
import io.mockx.service.service.protocol.log.RequestLogSink;
import io.mockx.service.service.protocol.resolution.EndpointResponseResolver;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.ssl.SslContext;

import io.mockx.service.service.protocol.http.HttpEndpointHandler;

public class HttpChannelInitializer extends ChannelInitializer<SocketChannel> {

    private final SslContext sslContext;
    private final EndpointRegistry endpointRegistry;
    private final long serverId;
    private final RequestLogSink requestLogSink;
    private final EndpointResponseResolver responseResolver;

    public HttpChannelInitializer(SslContext sslContext, EndpointRegistry endpointRegistry,
                                  long serverId, RequestLogSink requestLogSink, EndpointResponseResolver responseResolver) {
        this.sslContext = sslContext;
        this.endpointRegistry = endpointRegistry;
        this.serverId = serverId;
        this.requestLogSink = requestLogSink;
        this.responseResolver = responseResolver;
    }

    @Override
    protected void initChannel(SocketChannel ch) {
        if (sslContext != null) {
            ch.pipeline().addLast(sslContext.newHandler(ch.alloc()));
        }
        ch.pipeline().addLast(new HttpServerCodec());
        ch.pipeline().addLast(new HttpObjectAggregator(10 * 1024 * 1024));
        ch.pipeline().addLast(new HttpEndpointHandler(endpointRegistry, serverId, requestLogSink, responseResolver));
    }
}
