package io.mockx;

import io.mockx.entity.EndpointEntity;
import io.mockx.entity.SceneEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.protocol.websocket.WebSocketProtocolServer;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.http.HttpClientCodec;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketClientHandshaker;
import io.netty.handler.codec.http.websocketx.WebSocketClientHandshakerFactory;
import io.netty.handler.codec.http.websocketx.WebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketVersion;
import org.junit.jupiter.api.Test;

import java.net.ServerSocket;
import java.net.URI;
import java.util.Collections;
import java.util.HashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WebSocketMockLoopTest {

    @Test
    void webSocketTextFrameTriggersSceneResponse() throws Exception {
        int port = freePort();
        WebSocketProtocolServer server = new WebSocketProtocolServer(server(port));
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setId(1L); endpoint.setServerId(1L); endpoint.setName("events");
        endpoint.setRoute(mapOf("path", "/events"));
        SceneEntity scene = new SceneEntity();
        scene.setId(1L); scene.setEndpointId(1L); scene.setName("ping");
        scene.setCondition(mapOf("payload", mapOf("type", "ping")));
        scene.setResponsePayload(mapOf("payload", mapOf("type", "pong")));
        server.apply(Collections.singletonList(endpoint), Collections.singletonMap(1L, Collections.singletonList(scene)));
        server.start();
        EventLoopGroup group = new NioEventLoopGroup();
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> response = new AtomicReference<>();
        try {
            WebSocketClientHandshaker handshaker = WebSocketClientHandshakerFactory.newHandshaker(
                    new URI("ws://127.0.0.1:" + port + "/events"), WebSocketVersion.V13, null, true, null);
            Channel channel = new Bootstrap().group(group).channel(NioSocketChannel.class)
                    .handler(new ChannelInitializer<SocketChannel>() {
                        @Override protected void initChannel(SocketChannel socket) {
                            socket.pipeline().addLast(new HttpClientCodec());
                            socket.pipeline().addLast(new HttpObjectAggregator(8192));
                            socket.pipeline().addLast(new ClientHandler(handshaker, latch, response));
                        }
                    }).connect("127.0.0.1", port).sync().channel();
            handshaker.handshake(channel);
            assertTrue(latch.await(5, TimeUnit.SECONDS));
            assertEquals("{\"type\":\"pong\"}", response.get());
            channel.close().sync();
        } finally {
            group.shutdownGracefully();
            server.stop();
        }
    }

    private static class ClientHandler extends SimpleChannelInboundHandler<Object> {
        private final WebSocketClientHandshaker handshaker;
        private final CountDownLatch latch;
        private final AtomicReference<String> response;
        ClientHandler(WebSocketClientHandshaker handshaker, CountDownLatch latch, AtomicReference<String> response) {
            this.handshaker = handshaker; this.latch = latch; this.response = response;
        }
        @Override protected void channelRead0(ChannelHandlerContext ctx, Object message) {
            if (!handshaker.isHandshakeComplete()) {
                handshaker.finishHandshake(ctx.channel(), (io.netty.handler.codec.http.FullHttpResponse) message);
                ctx.writeAndFlush(new TextWebSocketFrame("{\"type\":\"ping\"}"));
            } else if (message instanceof TextWebSocketFrame) {
                response.set(((TextWebSocketFrame) message).text()); latch.countDown();
            }
        }
    }

    private static ServerEntity server(int port) { ServerEntity s = new ServerEntity(); s.setId(1L); s.setName("ws"); s.setHost("127.0.0.1"); s.setPort(port); return s; }
    private static HashMap<String, Object> mapOf(Object... entries) { HashMap<String, Object> r = new HashMap<>(); for (int i = 0; i < entries.length; i += 2) r.put((String) entries[i], entries[i + 1]); return r; }
    private static int freePort() throws Exception { try (ServerSocket socket = new ServerSocket(0)) { return socket.getLocalPort(); } }
}
