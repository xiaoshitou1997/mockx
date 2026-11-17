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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * DICT-03：字典外 AVP 的 wire 级双向透传。
 * 请求侧：客户端携带字典外 AVP(code=999999) → 解码保留为 AVP-999999（hex），不出现在已知 AVP 名下；
 * 响应侧：场景以显式声明 {code,type,value} 透传同一 AVP → 客户端在 CCA wire 字节里原样收回到该 code。
 */
class DiameterDictPassthroughLoopTest {

    private static final long UNKNOWN_AVP_CODE = 999999L;
    private static final String UNKNOWN_AVP_KEY = "AVP-999999";
    private static final String UNKNOWN_AVP_VALUE = "custom-passthrough";

    private DiameterProtocolServer server;
    private int port;

    @BeforeEach
    void setUp() throws Exception {
        port = freePort();
        server = new DiameterProtocolServer(serverEntity(4L, "diameter-dict-passthrough", port));

        SceneEntity scene = new SceneEntity();
        scene.setId(1L);
        scene.setEndpointId(1L);
        scene.setName("echo-unknown-avp");
        Map<String, Object> avps = new HashMap<>();
        // 场景侧透传：显式声明字典外 AVP（code+type+value）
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
            cer.setCommandCode(DiameterConstants.CMD_CER);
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
            assertEquals(2001L, ((Number) cea.avp("Result-Code")).longValue());

            // CCR 携带字典外 AVP（客户端侧同样用显式声明发出）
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

            // 响应侧 wire 级断言：CCA 收回 code=999999 的 AVP；解码侧未知 AVP 以 hex 呈现，
            // hex 还原后必须与原始字节一致（字节级透传不丢不改）
            assertEquals(272, cca.getCommandCode());
            assertEquals(2001L, ((Number) cca.avp("Result-Code")).longValue());
            Object echoed = cca.avp(UNKNOWN_AVP_KEY);
            assertNotNull(echoed, "CCA 应包含字典外 AVP(code=999999) 的透传结果");
            byte[] echoedBytes = hexToBytes(String.valueOf(echoed));
            assertEquals(UNKNOWN_AVP_VALUE, new String(echoedBytes, java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    // ---------- helpers ----------

    private static byte[] hexToBytes(String hex) {
        byte[] out = new byte[hex.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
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
