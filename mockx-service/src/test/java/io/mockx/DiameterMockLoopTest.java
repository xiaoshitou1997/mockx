package io.mockx;

import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.SceneEntity;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.service.protocol.diameter.DiameterPeerHandler;
import io.mockx.service.service.protocol.diameter.DiameterProtocolServer;
import io.mockx.service.service.protocol.diameter.codec.DiameterCodec;
import io.mockx.service.service.protocol.diameter.codec.TestAvpDefinitions;
import io.mockx.service.service.protocol.diameter.codec.DiameterMessage;
import io.mockx.service.service.protocol.log.RequestLogEvent;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.ArrayList;
import java.util.List;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class DiameterMockLoopTest {

    private static final DiameterCodec CODEC = TestAvpDefinitions.codec();

    private static final int CMD_CCR = 272;
    private static final long APP_ID = 4;

    @Test
    void diameterBusinessAnswer() throws Exception {
        int port = freePort();
        DiameterProtocolServer server = new DiameterProtocolServer(serverEntity(1L, "test-diameter", port), CODEC);
        AtomicReference<RequestLogEvent> requestLog = new AtomicReference<>();
        CountDownLatch requestLogLatch = new CountDownLatch(1);
        server.setRequestLogSink(event -> {
            requestLog.set(event);
            requestLogLatch.countDown();
        });
        applySnapshot(server);
        server.start();

        try (Socket socket = new Socket("127.0.0.1", port)) {
            socket.setSoTimeout(3000);
            OutputStream out = socket.getOutputStream();
            InputStream in = socket.getInputStream();

            write(out, cer());
            DiameterMessage cea = read(in);
            assertThat(cea.getCommandCode()).isEqualTo(DiameterPeerHandler.CMD_CER);
            assertThat(((Number) cea.avp("Result-Code")).longValue()).isEqualTo(2001L);

            write(out, ccr());
            DiameterMessage cca = read(in);
            assertThat(cca.getCommandCode()).isEqualTo(CMD_CCR);
            assertThat(cca.isRequest()).isFalse();
            assertThat(((Number) cca.avp("Result-Code")).longValue()).isEqualTo(2001L);
            assertThat(((Number) cca.avp("CC-Request-Number")).longValue()).isEqualTo(0L);
            assertThat(cca.avp("Session-Id")).isEqualTo("sess-1");
            requestLogLatch.await(1, TimeUnit.SECONDS);
            assertThat(requestLog.get()).isNotNull();
            assertThat(requestLog.get().getStatus()).isEqualTo(RequestLogStatusEnum.MATCHED);
        } finally {
            server.stop();
        }
    }

    @Test
    void diameterWatchdogAndDisconnect() throws Exception {
        int port = freePort();
        DiameterProtocolServer server = new DiameterProtocolServer(serverEntity(1L, "dwr-test", port), CODEC);
        server.start();

        try (Socket socket = new Socket("127.0.0.1", port)) {
            socket.setSoTimeout(3000);
            OutputStream out = socket.getOutputStream();
            InputStream in = socket.getInputStream();

            write(out, cer());
            read(in);

            DiameterMessage dwr = new DiameterMessage();
            dwr.setRequest(true);
            dwr.setCommandCode(DiameterPeerHandler.CMD_DWR);
            dwr.setApplicationId(0);
            dwr.setHopByHopId(3);
            dwr.setEndToEndId(3);
            dwr.putAvp("Origin-Host", "client.mockx.local");
            dwr.putAvp("Origin-Realm", "mockx.local");
            write(out, dwr);
            DiameterMessage dwa = read(in);
            assertThat(dwa.getCommandCode()).isEqualTo(DiameterPeerHandler.CMD_DWR);
            assertThat(dwa.isRequest()).isFalse();
            assertThat(((Number) dwa.avp("Result-Code")).longValue()).isEqualTo(2001L);

            DiameterMessage dpr = new DiameterMessage();
            dpr.setRequest(true);
            dpr.setCommandCode(DiameterPeerHandler.CMD_DPR);
            dpr.setApplicationId(0);
            dpr.setHopByHopId(4);
            dpr.setEndToEndId(4);
            dpr.putAvp("Origin-Host", "client.mockx.local");
            dpr.putAvp("Origin-Realm", "mockx.local");
            write(out, dpr);
            DiameterMessage dpa = read(in);
            assertThat(dpa.getCommandCode()).isEqualTo(DiameterPeerHandler.CMD_DPR);
            assertThat(((Number) dpa.avp("Result-Code")).longValue()).isEqualTo(2001L);
        } finally {
            server.stop();
        }
    }

    @Test
    void diameterSceneMissReturnsUnableToDeliver() throws Exception {
        int port = freePort();
        DiameterProtocolServer server = new DiameterProtocolServer(serverEntity(1L, "miss-test", port), CODEC);
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setId(1L); endpoint.setName("CCR");
        endpoint.setRoute(mapOf("command_code", CMD_CCR, "application_id", (int) APP_ID));
        server.apply(Collections.singletonList(endpoint), Collections.emptyMap());
        server.start();

        try (Socket socket = new Socket("127.0.0.1", port)) {
            socket.setSoTimeout(3000);
            OutputStream out = socket.getOutputStream();
            InputStream in = socket.getInputStream();
            write(out, cer());
            read(in);
            write(out, ccr());
            DiameterMessage cca = read(in);
            assertThat(((Number) cca.avp("Result-Code")).longValue()).isEqualTo(3002L);
        } finally {
            server.stop();
        }
    }

    @Test
    void diameterEndpointMissReturnsCommandUnsupported() throws Exception {
        int port = freePort();
        DiameterProtocolServer server = new DiameterProtocolServer(serverEntity(1L, "ep-miss", port), CODEC);
        server.start();

        try (Socket socket = new Socket("127.0.0.1", port)) {
            socket.setSoTimeout(3000);
            OutputStream out = socket.getOutputStream();
            InputStream in = socket.getInputStream();
            write(out, cer());
            read(in);
            write(out, ccr());
            DiameterMessage cca = read(in);
            assertThat(((Number) cca.avp("Result-Code")).longValue()).isEqualTo(3001L);
        } finally {
            server.stop();
        }
    }

    @Test
    void diameterAnswerMessageRecorded() throws Exception {
        int port = freePort();
        DiameterProtocolServer server = new DiameterProtocolServer(serverEntity(1L, "answer-test", port), CODEC);
        List<RequestLogEvent> logs = Collections.synchronizedList(new ArrayList<>());
        server.setRequestLogSink(logs::add);
        server.start();

        try (Socket socket = new Socket("127.0.0.1", port)) {
            socket.setSoTimeout(3000);
            OutputStream out = socket.getOutputStream();
            InputStream in = socket.getInputStream();
            write(out, cer());
            read(in);

            DiameterMessage answer = new DiameterMessage();
            answer.setRequest(false);
            answer.setCommandCode(DiameterPeerHandler.CMD_DWR);
            answer.setApplicationId(0);
            answer.setHopByHopId(5);
            answer.setEndToEndId(5);
            answer.putAvp("Result-Code", 2001L);
            write(out, answer);
            awaitCondition(() -> logs.stream().anyMatch(l -> "answer-received".equals(l.getErrorMessage())), 3000);
        } finally {
            server.stop();
        }
        assertThat(logs.stream().anyMatch(l -> "answer-received".equals(l.getErrorMessage()))).as("应记录 incoming answer 消息").isTrue();
    }

    private DiameterMessage cer() {
        DiameterMessage msg = new DiameterMessage();
        msg.setRequest(true);
        msg.setCommandCode(DiameterPeerHandler.CMD_CER);
        msg.setApplicationId(0);
        msg.setHopByHopId(1);
        msg.setEndToEndId(1);
        msg.putAvp("Origin-Host", "client.mockx.local");
        msg.putAvp("Origin-Realm", "mockx.local");
        msg.putAvp("Host-IP-Address", "127.0.0.1");
        msg.putAvp("Vendor-Id", 0L);
        msg.putAvp("Product-Name", "MockX-Test-Client");
        return msg;
    }

    private DiameterMessage ccr() {
        DiameterMessage msg = new DiameterMessage();
        msg.setRequest(true);
        msg.setCommandCode(CMD_CCR);
        msg.setApplicationId(APP_ID);
        msg.setHopByHopId(2);
        msg.setEndToEndId(2);
        msg.putAvp("Session-Id", "sess-1");
        msg.putAvp("Origin-Host", "client.mockx.local");
        msg.putAvp("Origin-Realm", "mockx.local");
        msg.putAvp("CC-Request-Type", 1L);
        return msg;
    }

    private static Map<String, Object> mapOf(Object... kvs) {
        HashMap<String, Object> m = new HashMap<>();
        for (int i = 0; i < kvs.length; i += 2) {
            m.put((String) kvs[i], kvs[i + 1]);
        }
        return m;
    }

    private void applySnapshot(DiameterProtocolServer server) {
        HashMap<String, Object> avps = new HashMap<>();
        avps.put("CC-Request-Number", 0);
        avps.put("CC-Request-Type", 1);

        SceneEntity scene = new SceneEntity();
        scene.setId(1L);
        scene.setEndpointId(1L);
        scene.setName("ccr-default");
        scene.setCondition(mapOf("route", mapOf("command_code", CMD_CCR, "application_id", (int) APP_ID)));
        scene.setResponsePayload(mapOf(
                "Result-Code", 2001,
                "avps", avps));

        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setId(1L);
        endpoint.setName("CCR");
        endpoint.setRoute(mapOf("command_code", CMD_CCR, "application_id", (int) APP_ID));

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

    private void write(OutputStream out, DiameterMessage msg) throws Exception {
        ByteBuf buf = CODEC.encode(msg);
        byte[] bytes = new byte[buf.readableBytes()];
        buf.readBytes(bytes);
        buf.release();
        out.write(bytes);
        out.flush();
    }

    private DiameterMessage read(InputStream in) throws Exception {
        byte[] header = readN(in, 4);
        int length = ((header[1] & 0xFF) << 16) | ((header[2] & 0xFF) << 8) | (header[3] & 0xFF);
        byte[] rest = readN(in, length - 4);
        byte[] full = new byte[length];
        System.arraycopy(header, 0, full, 0, 4);
        System.arraycopy(rest, 0, full, 4, rest.length);
        ByteBuf buf = Unpooled.wrappedBuffer(full);
        try {
            return CODEC.decode(buf);
        } finally {
            buf.release();
        }
    }

    private byte[] readN(InputStream in, int n) throws Exception {
        byte[] data = new byte[n];
        int read = 0;
        while (read < n) {
            int r = in.read(data, read, n - read);
            if (r < 0) {
                throw new IllegalStateException("连接提前关闭");
            }
            read += r;
        }
        return data;
    }

    private int freePort() throws Exception {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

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
