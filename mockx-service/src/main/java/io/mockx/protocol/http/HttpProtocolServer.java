package io.mockx.protocol.http;

import io.mockx.protocol.TlsSupport;
import io.mockx.entity.ServerEntity;
import io.mockx.protocol.AbstractProtocolServer;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

/**
 * Real HTTP server: Netty listener with built-in HTTP codec, keep-alive, TLS, and basic 4xx/5xx handling.
 * One instance = one running HTTP service, holding startup parameters and the endpoints snapshot.
 */
public class HttpProtocolServer extends AbstractProtocolServer {

    private static final Logger log = LoggerFactory.getLogger(HttpProtocolServer.class);

    private Channel channel;
    private EventLoopGroup boss;
    private EventLoopGroup worker;

    public HttpProtocolServer(ServerEntity server) {
        super(server);
    }

    @Override
    public void start() throws Exception {
        SslContext sslContext = buildSslContext();
        boss = new NioEventLoopGroup(1);
        worker = new NioEventLoopGroup();
        try {
            ServerBootstrap bootstrap = new ServerBootstrap();
            bootstrap.group(boss, worker)
                    .channel(NioServerSocketChannel.class)
                    .option(ChannelOption.SO_REUSEADDR, true)
                    .childHandler(new HttpChannelInitializer(sslContext, endpointRegistry, server.getId(), requestLogSink, responseResolver));
            String host = server.getHost();
            String bindHost = StringUtils.isBlank(host) ? "0.0.0.0" : host.trim();
            channel = bootstrap.bind(bindHost, server.getPort()).sync().channel();
            log.info("HTTP server started: id={} port={}", server.getId(), server.getPort());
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
            if (boss != null) {
                boss.shutdownGracefully(0, 5, TimeUnit.SECONDS).syncUninterruptibly();
                boss = null;
            }
            if (worker != null) {
                worker.shutdownGracefully(0, 5, TimeUnit.SECONDS).syncUninterruptibly();
                worker = null;
            }
        }
        if (c != null) {
            log.info("HTTP server stopped: id={}", server.getId());
        }
    }

    private SslContext buildSslContext() throws Exception {
        return TlsSupport.sslContext(server);
    }
}
