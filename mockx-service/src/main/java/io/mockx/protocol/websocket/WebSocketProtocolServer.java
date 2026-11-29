package io.mockx.protocol.websocket;

import io.mockx.protocol.TlsSupport;
import io.mockx.entity.ServerEntity;
import io.mockx.protocol.AbstractProtocolServer;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.channel.group.ChannelGroup;
import io.netty.channel.group.DefaultChannelGroup;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import org.apache.commons.lang3.StringUtils;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.LinkedHashMap;
/**
 * WebSocket server. Endpoint route uses path; a Scene response uses payload or body and optional broadcast=true.
 */
public class WebSocketProtocolServer extends AbstractProtocolServer {

    private Channel channel;
    private EventLoopGroup boss;
    private EventLoopGroup worker;
    private final ChannelGroup clients = new DefaultChannelGroup(io.netty.util.concurrent.GlobalEventExecutor.INSTANCE);

    public WebSocketProtocolServer(ServerEntity server) {
        super(server);
    }

    @Override
    public void start() throws Exception {
        SslContext sslContext = sslContext();
        boss = new NioEventLoopGroup(1);
        worker = new NioEventLoopGroup();
        try {
            channel = new ServerBootstrap().group(boss, worker).channel(NioServerSocketChannel.class)
                    .option(ChannelOption.SO_REUSEADDR, true)
                    .childHandler(new io.netty.channel.ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel socket) {
                            if (sslContext != null) socket.pipeline().addLast(sslContext.newHandler(socket.alloc()));
                            socket.pipeline().addLast(new HttpServerCodec());
                            socket.pipeline().addLast(new HttpObjectAggregator(10 * 1024 * 1024));
                            socket.pipeline().addLast(new WebSocketEndpointHandler(endpointRegistry, server.getId(),
                                    requestLogSink, responseResolver, clients));
                        }
                    }).bind(bindHost(), server.getPort()).sync().channel();
        } catch (Exception e) {
            boss.shutdownGracefully();
            worker.shutdownGracefully();
            throw e;
        }
    }

    @Override
    public void stop() {
        Channel current = channel;
        channel = null;
        if (current != null) current.close().syncUninterruptibly();
        clients.close().awaitUninterruptibly();
        if (boss != null) {
            boss.shutdownGracefully(0, 5, TimeUnit.SECONDS).syncUninterruptibly();
            boss = null;
        }
        if (worker != null) {
            worker.shutdownGracefully(0, 5, TimeUnit.SECONDS).syncUninterruptibly();
            worker = null;
        }
    }

    @Override
    public List<Map<String, Object>> sessionsSnapshot() {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Channel client : clients) {
            if (!client.isActive()) {
                continue;
            }
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("remote", String.valueOf(client.remoteAddress()));
            result.add(view);
        }
        return result;
    }

    private String bindHost() {
        return StringUtils.isBlank(server.getHost()) ? "0.0.0.0" : server.getHost().trim();
    }

    private SslContext sslContext() throws Exception {
        return TlsSupport.sslContext(server);
    }
}
