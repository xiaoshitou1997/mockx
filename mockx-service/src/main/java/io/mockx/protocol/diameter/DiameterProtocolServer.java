package io.mockx.protocol.diameter;

import io.mockx.entity.ServerEntity;
import io.mockx.protocol.AbstractProtocolServer;
import io.mockx.protocol.TlsSupport;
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


/**
 * 真实 DIAMETER Peer/Server：自研 Netty 编解码承载 CER/CEA、DWR/DWA、DPR/DPA 与连接状态机，
 * 业务路由（Command-Code + Application-Id）与 Scene 匹配决定 Answer 的 Result-Code 与 AVP。
 * 一个实例 = 一个运行中的 Peer。
 */
public class DiameterProtocolServer extends AbstractProtocolServer {

    private static final Logger log = LoggerFactory.getLogger(DiameterProtocolServer.class);

    private final DiameterSessionManager sessionManager = new DiameterSessionManager();
    private Channel channel;
    private EventLoopGroup boss;
    private EventLoopGroup worker;

    public DiameterProtocolServer(ServerEntity server) {
        super(server);
    }

    @Override
    public java.util.List<java.util.Map<String, Object>> sessionsSnapshot() {
        return sessionManager.snapshot();
    }

    @Override
    public void start() throws Exception {
        SslContext sslContext = TlsSupport.sslContext(server);
        boss = new NioEventLoopGroup(1);
        worker = new NioEventLoopGroup();
        try {
            ServerBootstrap bootstrap = new ServerBootstrap();
            bootstrap.group(boss, worker)
                    .channel(NioServerSocketChannel.class)
                    .option(ChannelOption.SO_REUSEADDR, true)
                    .childHandler(new DiameterChannelInitializer(endpointRegistry, server.getId(), requestLogSink, responseResolver, sslContext, sessionManager));
            String host = server.getHost();
            String bindHost = StringUtils.isBlank(host) ? "0.0.0.0" : host.trim();
            channel = bootstrap.bind(bindHost, server.getPort()).sync().channel();
            log.info("DIAMETER Peer 已启动: id={} port={} tls={}", server.getId(), server.getPort(), sslContext != null);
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
            log.info("DIAMETER Peer 已停止: id={}", server.getId());
        }
    }
}
