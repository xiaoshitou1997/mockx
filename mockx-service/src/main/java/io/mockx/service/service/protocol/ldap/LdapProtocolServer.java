package io.mockx.service.service.protocol.ldap;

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
import io.mockx.service.service.protocol.ldap.LdapChannelInitializer;

import io.mockx.service.service.protocol.ldap.LdapSessionManager;

public class LdapProtocolServer extends AbstractProtocolServer {

    private static final String DEFAULT_HOST = "0.0.0.0";


    private final LdapSessionManager sessionManager = new LdapSessionManager();
    private Channel channel;
    private EventLoopGroup boss;
    private EventLoopGroup worker;

    public LdapProtocolServer(ServerEntity server) {
        super(server);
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
                    .childHandler(new LdapChannelInitializer(endpointRegistry, server.getId(), requestLogSink,
                            responseResolver, sslContext, sessionManager));
            String bindHost = StringUtils.isBlank(server.getHost())
                    ? DEFAULT_HOST : server.getHost().trim();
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
