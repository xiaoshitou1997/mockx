package io.mockx;

import io.mockx.entity.EndpointEntity;
import io.mockx.entity.SceneEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.protocol.diameter.DiameterProtocolServer;
import io.mockx.protocol.diameter.codec.DiameterCodec;
import io.mockx.protocol.diameter.codec.DiameterConstants;
import io.mockx.protocol.diameter.codec.DiameterMessage;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 协议 wire 级长尾（TEST_CASES.md PROTO-04）：
 * DIAMETER 多连接并发：3 条连接同时完成 CER/CEA + CCR/CCA，会话互不串扰。
 * （V2.8 起原 MQTT QoS2/遗嘱长尾用例随协议移除而删除。）
 */
class ProtocolLongtailLoopTest {

    // ---------------- DIAMETER 多连接并发 ----------------

    @Test
    void diameterMultipleConcurrentConnections() throws Exception {
        int port = freePort();
        DiameterProtocolServer server = new DiameterProtocolServer(serverEntity(3L, "diameter-multi", port));
        applyDiameterSnapshot(server);
        server.start();

        ExecutorService pool = Executors.newFixedThreadPool(3);
        try {
            java.util.List<java.util.concurrent.Future<String>> results = pool.invokeAll(java.util.Arrays.asList(
                    new DiameterSessionTask(port, 11, "sess-a"),
                    new DiameterSessionTask(port, 12, "sess-b"),
                    new DiameterSessionTask(port, 13, "sess-c")));
            for (java.util.concurrent.Future<String> f : results) {
                assertEquals("OK", f.get(10, TimeUnit.SECONDS));
            }
        } finally {
            pool.shutdownNow();
            server.stop();
        }
    }

    /** 单条 Diameter 连接：CER→CEA + CCR→CCA，返回自身 Session-Id 是否被正确应答。 */
    private static class DiameterSessionTask implements java.util.concurrent.Callable<String> {
        private final int port;
        private final int id;
        private final String session;

        DiameterSessionTask(int port, int id, String session) {
            this.port = port;
            this.id = id;
            this.session = session;
        }

        @Override
        public String call() throws Exception {
            try (Socket socket = new Socket("127.0.0.1", port)) {
                socket.setSoTimeout(5000);
                OutputStream out = socket.getOutputStream();
                InputStream in = socket.getInputStream();

                DiameterMessage cer = new DiameterMessage();
                cer.setRequest(true);
                cer.setCommandCode(DiameterConstants.CMD_CER);
                cer.setApplicationId(0);
                cer.setHopByHopId(id);
                cer.setEndToEndId(id);
                cer.putAvp("Origin-Host", "client-" + id + ".mockx.local");
                cer.putAvp("Origin-Realm", "mockx.local");
                cer.putAvp("Host-IP-Address", "127.0.0.1");
                cer.putAvp("Vendor-Id", 0L);
                cer.putAvp("Product-Name", "MockX-Multi-" + id);
                write(out, cer);
                DiameterMessage cea = read(in);
                assertEquals(DiameterConstants.CMD_CER, cea.getCommandCode());
                assertEquals(2001L, ((Number) cea.avp("Result-Code")).longValue());

                DiameterMessage ccr = new DiameterMessage();
                ccr.setRequest(true);
                ccr.setCommandCode(272);
                ccr.setApplicationId(4);
                ccr.setHopByHopId(id + 100);
                ccr.setEndToEndId(id + 100);
                ccr.putAvp("Session-Id", session);
                ccr.putAvp("Origin-Host", "client-" + id + ".mockx.local");
                ccr.putAvp("Origin-Realm", "mockx.local");
                ccr.putAvp("CC-Request-Type", 1L);
                write(out, ccr);
                DiameterMessage cca = read(in);
                assertEquals(272, cca.getCommandCode());
                assertEquals(2001L, ((Number) cca.avp("Result-Code")).longValue());
                assertEquals(session, cca.avp("Session-Id"));
                return "OK";
            }
        }
    }

    // ---------------- 共享助手 ----------------

    private static Map<String, Object> mapOf(Object... kvs) {
        HashMap<String, Object> m = new HashMap<>();
        for (int i = 0; i < kvs.length; i += 2) {
            m.put((String) kvs[i], kvs[i + 1]);
        }
        return m;
    }

    private void applyDiameterSnapshot(DiameterProtocolServer server) {
        HashMap<String, Object> avps = new HashMap<>();
        avps.put("CC-Request-Number", 0);
        avps.put("CC-Request-Type", 1);

        SceneEntity scene = new SceneEntity();
        scene.setId(1L);
        scene.setEndpointId(1L);
        scene.setName("ccr-default");
        scene.setCondition(mapOf("route", mapOf("command_code", 272, "application_id", 4)));
        scene.setResponsePayload(mapOf("Result-Code", 2001, "avps", avps));

        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setId(1L);
        endpoint.setName("CCR");
        endpoint.setRoute(mapOf("command_code", 272, "application_id", 4));

        server.apply(Collections.singletonList(endpoint),
                Collections.singletonMap(1L, Collections.singletonList(scene)));
    }

    private ServerEntity serverEntity(long id, String name, int port) {
        ServerEntity server = new ServerEntity();
        server.setId(id);
        server.setName(name);
        server.setHost("127.0.0.1");
        server.setPort(port);
        server.setTlsEnabled(false);
        return server;
    }

    private int freePort() throws Exception {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private static void write(OutputStream out, DiameterMessage msg) throws Exception {
        ByteBuf buf = DiameterCodec.encode(msg);
        byte[] bytes = new byte[buf.readableBytes()];
        buf.readBytes(bytes);
        buf.release();
        out.write(bytes);
        out.flush();
    }

    private static DiameterMessage read(InputStream in) throws Exception {
        byte[] header = readN(in, 4);
        int length = ((header[1] & 0xFF) << 16) | ((header[2] & 0xFF) << 8) | (header[3] & 0xFF);
        byte[] rest = readN(in, length - 4);
        byte[] full = new byte[length];
        System.arraycopy(header, 0, full, 0, 4);
        System.arraycopy(rest, 0, full, 4, rest.length);
        ByteBuf buf = Unpooled.wrappedBuffer(full);
        try {
            return DiameterCodec.decode(buf);
        } finally {
            buf.release();
        }
    }

    private static byte[] readN(InputStream in, int n) throws Exception {
        byte[] data = new byte[n];
        int read = 0;
        while (read < n) {
            int r = in.read(data, read, n - read);
            if (r < 0) {
                throw new IllegalStateException("connection closed");
            }
            read += r;
        }
        return data;
    }
}
