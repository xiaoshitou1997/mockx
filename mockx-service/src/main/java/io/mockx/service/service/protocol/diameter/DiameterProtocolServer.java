package io.mockx.service.service.protocol.diameter;

import io.mockx.service.entity.ServerEntity;
import io.mockx.service.service.protocol.AbstractProtocolServer;
import io.mockx.service.service.protocol.diameter.codec.DiameterCodec;
import io.mockx.service.service.protocol.TlsUtils;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.ssl.SslContext;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;
import io.mockx.service.service.protocol.diameter.DiameterChannelInitializer;

import io.mockx.service.service.protocol.diameter.DiameterSessionManager;

public class DiameterProtocolServer extends AbstractProtocolServer {

    private static final Logger log = LoggerFactory.getLogger(DiameterProtocolServer.class);

    private final DiameterSessionManager sessionManager = new DiameterSessionManager();
    private final DiameterCodec codec;
    private Channel channel;
    private EventLoopGroup boss;
    private EventLoopGroup worker;

    public DiameterProtocolServer(ServerEntity server, DiameterCodec codec) {
        super(server);
        this.codec = codec;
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
                    .childHandler(new DiameterChannelInitializer(endpointRegistry, server.getId(), requestLogSink, responseResolver, sslContext, sessionManager, codec));
            String host = server.getHost();
            String bindHost = StringUtils.isBlank(host) ? "0.0.0.0" : host.trim();
            channel = bootstrap.bind(bindHost, server.getPort()).sync().channel();
            log.info("DIAMETER peer started: id={} port={} tls={}", server.getId(), server.getPort(), sslContext != null);
        } catch (Exception e) {
            boss.shutdownGracefully();
            worker.shutdownGracefully();
            throw e;
        }
    }

    @Override
    public void stop() {
        Channel c = channel;
        channel = null;
        try {
            if (c != null) {
                c.close().sync();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            sessionManager.clear();
            if (boss != null) {
                boss.shutdownGracefully();
                boss = null;
            }
            if (worker != null) {
                worker.shutdownGracefully();
                worker = null;
            }
        }
        if (c != null) {
            log.info("DIAMETER peer stopped: id={}", server.getId());
        }
    }
}
