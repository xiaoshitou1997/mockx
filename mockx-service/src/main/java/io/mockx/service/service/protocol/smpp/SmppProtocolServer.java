package io.mockx.service.service.protocol.smpp;

import io.mockx.service.entity.ServerEntity;
import io.mockx.service.service.protocol.AbstractProtocolServer;
import io.mockx.service.service.protocol.TlsUtils;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.ssl.SslContext;
import org.apache.commons.lang3.StringUtils;

import java.util.List;
import java.util.Map;
import io.mockx.service.service.protocol.smpp.SmppChannelInitializer;

import io.mockx.service.service.protocol.smpp.SmppSessionManager;

public class SmppProtocolServer extends AbstractProtocolServer {

    private final SmppSessionManager sessionManager = new SmppSessionManager();
    private Channel channel;
    private EventLoopGroup boss;
    private EventLoopGroup worker;

    public SmppProtocolServer(ServerEntity server) {
        super(server);
    }

    public SmppSessionManager getSessionManager() {
        return sessionManager;
    }

    @Override
    public List<Map<String, Object>> sessionsSnapshot() {
        return sessionManager.snapshot();
    }

    @Override
    public void start() throws Exception {
        SslContext sslContext = TlsUtils.buildSslContext(server);
        boss = new NioEventLoopGroup(1);
        worker = new NioEventLoopGroup();
        try {
            ServerBootstrap bootstrap = new ServerBootstrap();
            bootstrap.group(boss, worker)
                    .channel(NioServerSocketChannel.class)
                    .option(ChannelOption.SO_REUSEADDR, true)
                    .childHandler(new SmppChannelInitializer(endpointRegistry, server.getId(), requestLogSink,
                            responseResolver, sessionManager, sslContext));
            String bindHost = StringUtils.isBlank(server.getHost()) ? "0.0.0.0" : server.getHost().trim();
            channel = bootstrap.bind(bindHost, server.getPort()).sync().channel();
        } catch (Exception e) {
            shutdownGroups();
            throw e;
        }
    }

    @Override
    public void stop() {
        Channel current = channel;
        channel = null;
        if (current != null) {
            current.close().syncUninterruptibly();
        }
        sessionManager.clear();
        shutdownGroups();
    }

    private void shutdownGroups() {
        if (boss != null) {
            boss.shutdownGracefully();
            boss = null;
        }
        if (worker != null) {
            worker.shutdownGracefully();
            worker = null;
        }
    }
}
