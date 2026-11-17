package io.mockx.protocol.http;

import io.mockx.protocol.model.EndpointRegistry;
import io.mockx.protocol.log.RequestLogSink;
import io.mockx.protocol.response.EndpointResponseResolver;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.ssl.SslContext;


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
