package io.mockx;

import io.mockx.entity.EndpointEntity;
import io.mockx.entity.SceneEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.protocol.websocket.WebSocketProtocolServer;
import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpClientCodec;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame;
import io.netty.handler.codec.http.websocketx.PingWebSocketFrame;
import io.netty.handler.codec.http.websocketx.PongWebSocketFrame;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketClientHandshaker;
import io.netty.handler.codec.http.websocketx.WebSocketClientHandshakerFactory;
import io.netty.handler.codec.http.websocketx.WebSocketVersion;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.List;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WebSocketBranchLoopTest {

    @Test
    void pingFrameGetsPongResponse() throws Exception {
        int port = freePort();
        try (WsServer s = startServer(port)) {
            CountDownLatch latch = new CountDownLatch(1);
            AtomicReference<String> got = new AtomicReference<>();
            Channel ch = connect(port, s.group, "/events",
                    (ctx, m) -> { if (m instanceof PongWebSocketFrame) { got.set("pong"); latch.countDown(); } },
                    c -> c.writeAndFlush(new PingWebSocketFrame(Unpooled.wrappedBuffer("hi".getBytes(StandardCharsets.UTF_8)))));
            s.channels.add(ch);
            assertTrue(latch.await(5, TimeUnit.SECONDS), "expected to receive a Pong");
            assertEquals("pong", got.get());
        }
    }

    @Test
    void binaryFrameTriggersSceneResponse() throws Exception {
        int port = freePort();
        try (WsServer s = startServer(port)) {
            CountDownLatch latch = new CountDownLatch(1);
            AtomicReference<String> got = new AtomicReference<>();
            Channel ch = connect(port, s.group, "/events",
                    (ctx, m) -> { if (m instanceof TextWebSocketFrame) { got.set(((TextWebSocketFrame) m).text()); latch.countDown(); } },
                    c -> c.writeAndFlush(new BinaryWebSocketFrame(Unpooled.wrappedBuffer(new byte[]{1, 2, 3}))));
            s.channels.add(ch);
            assertTrue(latch.await(5, TimeUnit.SECONDS), "expected to receive a text response");
            assertEquals("ack", got.get());
        }
    }

    @Test
    void broadcastFrameGoesToAllClients() throws Exception {
        int port = freePort();
        try (WsServer s = startServer(port)) {
            CountDownLatch latch = new CountDownLatch(2);
            CountDownLatch bothReady = new CountDownLatch(2);
            AtomicReference<String> r1 = new AtomicReference<>();
            AtomicReference<String> r2 = new AtomicReference<>();
            Channel c1 = connect(port, s.group, "/events",
                    (ctx, m) -> { if (m instanceof TextWebSocketFrame) { r1.set(((TextWebSocketFrame) m).text()); latch.countDown(); } },
                    c -> {
                        bothReady.countDown();
                        try { if (bothReady.await(5, TimeUnit.SECONDS)) c.writeAndFlush(new TextWebSocketFrame("{\"msg\":\"go\"}")); }
                        catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
                    });
            Channel c2 = connect(port, s.group, "/events",
                    (ctx, m) -> { if (m instanceof TextWebSocketFrame) { r2.set(((TextWebSocketFrame) m).text()); latch.countDown(); } },
                    c -> bothReady.countDown());
            s.channels.add(c1); s.channels.add(c2);
            assertTrue(latch.await(5, TimeUnit.SECONDS), "both clients should receive the broadcast");
            assertEquals("ack", r1.get());
            assertEquals("ack", r2.get());
        }
    }

    @Test
    void broadcastDoesNotReachAnotherMockServer() throws Exception {
        int firstPort = freePort();
        int secondPort = freePort();
        try (WsServer first = startServer(firstPort); WsServer second = startServer(secondPort)) {
            CountDownLatch firstReceived = new CountDownLatch(1);
            CountDownLatch secondReceived = new CountDownLatch(1);
            Channel firstClient = connect(firstPort, first.group, "/events",
                    (ctx, m) -> { if (m instanceof TextWebSocketFrame) firstReceived.countDown(); },
                    channel -> channel.writeAndFlush(new TextWebSocketFrame("{\"msg\":\"go\"}")));
            Channel secondClient = connect(secondPort, second.group, "/events",
                    (ctx, m) -> { if (m instanceof TextWebSocketFrame) secondReceived.countDown(); }, null);
            first.channels.add(firstClient);
            second.channels.add(secondClient);
            assertTrue(firstReceived.await(5, TimeUnit.SECONDS), "broadcast should reach clients of the same Mock Server");
            assertEquals(1, secondReceived.getCount(), "broadcast must not reach clients of another Mock Server");
        }
    }

    @Test
    void sceneMissDoesNotReply() throws Exception {
        int port = freePort();
        WebSocketProtocolServer server = new WebSocketProtocolServer(server(port));
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setId(1L); endpoint.setServerId(1L); endpoint.setName("events");
        endpoint.setRoute(mapOf("path", "/events"));
        server.apply(Collections.singletonList(endpoint), Collections.emptyMap());
        server.start();
        EventLoopGroup group = new NioEventLoopGroup();
        CountDownLatch unexpected = new CountDownLatch(1);
        try {
            Channel channel = connect(port, group, "/events",
                    (ctx, m) -> { if (m instanceof TextWebSocketFrame) unexpected.countDown(); },
                    c -> c.writeAndFlush(new TextWebSocketFrame("{\"msg\":\"nope\"}")));
            // Give the server a definite processing window: bounded wait instead of a fixed sleep (timeout means "no business frame was indeed received")
            // Receiving a business frame ends the wait immediately (the assertion will fail); if none arrives, wait out the window and assert the connection is still alive
            awaitCondition(() -> unexpected.getCount() == 0 || !channel.isActive(), 800);
            assertTrue(channel.isActive(), "connection should stay open on scene miss");
            assertEquals(1, unexpected.getCount(), "should not receive a business frame");
            channel.close().sync();
        } finally {
            group.shutdownGracefully();
            server.stop();
        }
    }

    private WsServer startServer(int port) throws Exception {
        WebSocketProtocolServer server = new WebSocketProtocolServer(server(port));
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setId(1L); endpoint.setServerId(1L); endpoint.setName("events");
        endpoint.setRoute(mapOf("path", "/events"));
        SceneEntity scene = new SceneEntity();
        scene.setId(1L); scene.setEndpointId(1L); scene.setName("default");
        scene.setCondition(Collections.emptyMap());
        scene.setResponsePayload(mapOf("payload", "ack", "broadcast", true));
        server.apply(Collections.singletonList(endpoint), Collections.singletonMap(1L, Collections.singletonList(scene)));
        server.start();
        return new WsServer(port, new NioEventLoopGroup());
    }

    private static final class WsServer implements AutoCloseable {
        final int port; final EventLoopGroup group;
        final List<Channel> channels = new CopyOnWriteArrayList<>();
        WsServer(int port, EventLoopGroup group) { this.port = port; this.group = group; }
        @Override public void close() {
            for (Channel ch : channels) ch.close().awaitUninterruptibly();
            group.shutdownGracefully();
        }
    }

    private Channel connect(int port, EventLoopGroup group, String path, Consumer2 consumer, Consumer<Channel> afterHandshake) throws Exception {
        WebSocketClientHandshaker handshaker = WebSocketClientHandshakerFactory.newHandshaker(
                new URI("ws://127.0.0.1:" + port + path), WebSocketVersion.V13, null, true, null);
        Channel channel = new Bootstrap().group(group).channel(NioSocketChannel.class)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override protected void initChannel(SocketChannel socket) {
                        socket.pipeline().addLast(new HttpClientCodec());
                        socket.pipeline().addLast(new HttpObjectAggregator(8192));
                        socket.pipeline().addLast(new HandshakeHandler(handshaker, consumer, afterHandshake));
                    }
                }).connect("127.0.0.1", port).sync().channel();
        handshaker.handshake(channel);
        return channel;
    }

    private interface Consumer2 { void accept(ChannelHandlerContext ctx, Object message) throws Exception; }

    private static class HandshakeHandler extends SimpleChannelInboundHandler<Object> {
        private final WebSocketClientHandshaker handshaker;
        private final Consumer2 consumer;
        private final Consumer<Channel> afterHandshake;
        private boolean done = false;
        HandshakeHandler(WebSocketClientHandshaker h, Consumer2 c, Consumer<Channel> after) {
            handshaker = h; consumer = c; afterHandshake = after;
        }
        @Override protected void channelRead0(ChannelHandlerContext ctx, Object message) throws Exception {
            if (!handshaker.isHandshakeComplete()) {
                handshaker.finishHandshake(ctx.channel(), (FullHttpResponse) message);
                if (!done) { done = true; if (afterHandshake != null) afterHandshake.accept(ctx.channel()); }
                return;
            }
            consumer.accept(ctx, message);
        }
    }

    private static ServerEntity server(int port) {
        ServerEntity s = new ServerEntity(); s.setId(1L); s.setName("ws-branch"); s.setHost("127.0.0.1"); s.setPort(port); return s;
    }
    private static HashMap<String, Object> mapOf(Object... entries) {
        HashMap<String, Object> r = new HashMap<>();
        for (int i = 0; i < entries.length; i += 2) r.put((String) entries[i], entries[i + 1]);
        return r;
    }
    private static int freePort() throws Exception {
        try (ServerSocket socket = new ServerSocket(0)) { return socket.getLocalPort(); }
    }

    /** Bounded condition wait: returns as soon as the condition holds, only fails on timeout (replaces fixed sleep; spec "Testing" rule 6). */
    private static boolean awaitCondition(java.util.function.BooleanSupplier condition, long timeoutMillis) {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return true;
            }
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return condition.getAsBoolean();
    }
}
