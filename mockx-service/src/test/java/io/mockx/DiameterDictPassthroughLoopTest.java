package io.mockx;

import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.SceneEntity;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.service.protocol.diameter.DiameterPeerHandler;
import io.mockx.service.service.protocol.diameter.DiameterProtocolServer;
import io.mockx.service.service.protocol.diameter.codec.DiameterCodec;
import io.mockx.service.service.protocol.diameter.codec.TestAvpDefinitions;
import io.mockx.service.service.protocol.diameter.codec.DiameterMessage;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class DiameterDictPassthroughLoopTest {

    private static final DiameterCodec CODEC = TestAvpDefinitions.codec();

    private static final long UNKNOWN_AVP_CODE = 999999L;
    private static final String UNKNOWN_AVP_KEY = "AVP-999999";
    private static final String UNKNOWN_AVP_VALUE = "custom-passthrough";

    private DiameterProtocolServer server;
    private int port;

    @BeforeEach
    void setUp() throws Exception {
        port = freePort();
        server = new DiameterProtocolServer(serverEntity(4L, "diameter-dict-passthrough", port), CODEC);

        SceneEntity scene = new SceneEntity();
        scene.setId(1L);
        scene.setEndpointId(1L);
        scene.setName("echo-unknown-avp");
        Map<String, Object> avps = new HashMap<>();
        avps.put("Custom-Extension", mapOf(
                "code", UNKNOWN_AVP_CODE, "type", "OCTETSTRING", "value", UNKNOWN_AVP_VALUE));
        scene.setResponsePayload(mapOf("Result-Code", 2001L, "avps", avps));

        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setId(1L);
        endpoint.setName("CCR");
        endpoint.setRoute(mapOf("command_code", 272, "application_id", 4));

        server.apply(Collections.singletonList(endpoint),
                Collections.singletonMap(1L, Collections.singletonList(scene)));
        server.start();
    }

    @AfterEach
    void tearDown() {
        if (server != null) server.stop();
    }

    @Test
    void unknownAvpSurvivesRequestDecodeAndResponsePassthrough() throws Exception {
        try (Socket socket = new Socket("127.0.0.1", port)) {
            socket.setSoTimeout(5000);
            OutputStream out = socket.getOutputStream();
            InputStream in = socket.getInputStream();

            DiameterMessage cer = new DiameterMessage();
            cer.setRequest(true);
            cer.setCommandCode(DiameterPeerHandler.CMD_CER);
            cer.setApplicationId(0);
            cer.setHopByHopId(21);
            cer.setEndToEndId(21);
            cer.putAvp("Origin-Host", "dict-client.mockx.local");
            cer.putAvp("Origin-Realm", "mockx.local");
            cer.putAvp("Host-IP-Address", "127.0.0.1");
            cer.putAvp("Vendor-Id", 0L);
            cer.putAvp("Product-Name", "MockX-Dict");
            write(out, cer);
            DiameterMessage cea = read(in);
            assertThat(((Number) cea.avp("Result-Code")).longValue()).isEqualTo(2001L);

            DiameterMessage ccr = new DiameterMessage();
            ccr.setRequest(true);
            ccr.setCommandCode(272);
            ccr.setApplicationId(4);
            ccr.setHopByHopId(122);
            ccr.setEndToEndId(122);
            ccr.putAvp("Session-Id", "dict-passthrough-1");
            ccr.putAvp("Origin-Host", "dict-client.mockx.local");
            ccr.putAvp("Origin-Realm", "mockx.local");
            ccr.putAvp("CC-Request-Type", 1L);
            ccr.putAvp("CC-Request-Number", 0L);
            ccr.putAvp(UNKNOWN_AVP_KEY, mapOf(
                    "code", UNKNOWN_AVP_CODE, "type", "OCTETSTRING", "value", UNKNOWN_AVP_VALUE));
            write(out, ccr);
            DiameterMessage cca = read(in);

            assertThat(cca.getCommandCode()).isEqualTo(272);
            assertThat(((Number) cca.avp("Result-Code")).longValue()).isEqualTo(2001L);
            Object echoed = cca.avp(UNKNOWN_AVP_KEY);
            assertThat(echoed).as("CCA 应包含字典外 AVP(code=999999) 的透传结果").isNotNull();
            byte[] echoedBytes = hexToBytes(String.valueOf(echoed));
            assertThat(new String(echoedBytes, java.nio.charset.StandardCharsets.UTF_8)).isEqualTo(UNKNOWN_AVP_VALUE);
        }
    }

    private static byte[] hexToBytes(String hex) {
        byte[] out = new byte[hex.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    private static void write(OutputStream out, DiameterMessage msg) throws Exception {
        ByteBuf buf = CODEC.encode(msg);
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
            return CODEC.decode(buf);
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

    private static ServerEntity serverEntity(long id, String name, int port) {
        ServerEntity server = new ServerEntity();
        server.setId(id);
        server.setName(name);
        server.setHost("127.0.0.1");
        server.setPort(port);
        server.setTlsEnabled(false);
        return server;
    }

    private static int freePort() throws Exception {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private static Map<String, Object> mapOf(Object... kvs) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kvs.length; i += 2) {
            m.put((String) kvs[i], kvs[i + 1]);
        }
        return m;
    }
}
