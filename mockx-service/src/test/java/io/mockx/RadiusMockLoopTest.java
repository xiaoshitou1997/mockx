package io.mockx;

import io.mockx.entity.EndpointEntity;
import io.mockx.entity.SceneEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.protocol.log.RequestLogEvent;
import io.mockx.protocol.log.RequestLogStatus;
import io.mockx.protocol.radius.RadiusConstants;
import io.mockx.protocol.radius.RadiusPacket;
import io.mockx.protocol.radius.RadiusPacketCodec;
import io.mockx.protocol.radius.RadiusAttribute;
import io.mockx.protocol.radius.RadiusProtocolServer;
import org.junit.jupiter.api.Test;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RadiusMockLoopTest {

    private static final String SECRET = RadiusProtocolServer.DEFAULT_SHARED_SECRET;

    @Test
    void accessRequestMatchedReturnsAcceptWithVerifiedAuthenticator() throws Exception {
        int port = freePort();
        RadiusProtocolServer server = new RadiusProtocolServer(server(port));
        List<RequestLogEvent> logs = new CopyOnWriteArrayList<>();
        server.setRequestLogSink(logs::add);
        applyScenes(server);
        server.start();

        try (DatagramSocket client = new DatagramSocket()) {
            client.setSoTimeout(5000);
            byte[] requestAuthenticator = random16();
            byte[] request = buildPacket(RadiusConstants.ACCESS_REQUEST, 42, requestAuthenticator,
                    attr(RadiusConstants.ATTR_USER_NAME, "alice"),
                    attr(RadiusConstants.ATTR_USER_PASSWORD, "encrypted".getBytes(StandardCharsets.ISO_8859_1)));
            client.send(new DatagramPacket(request, request.length,
                    InetAddress.getByName("127.0.0.1"), port));

            byte[] buffer = new byte[4096];
            DatagramPacket response = new DatagramPacket(buffer, buffer.length);
            client.receive(response);

            RadiusPacket parsed = RadiusPacketCodec.decode(Arrays.copyOf(response.getData(), response.getLength()));
            assertEquals(RadiusConstants.ACCESS_ACCEPT, parsed.getCode());
            assertEquals(42, parsed.getIdentifier());
            // Response Authenticator 校验
            byte[] body = Arrays.copyOfRange(response.getData(), 0, response.getLength());
            assertTrue(verifyAuthenticator(body, requestAuthenticator));
            // Reply-Message 回带
            String reply = attrValue(parsed, RadiusConstants.ATTR_REPLY_MESSAGE);
            assertEquals("Welcome alice", reply);
            // 日志
            assertTrue(logs.stream().anyMatch(log -> log.getStatus() == RequestLogStatus.MATCHED
                    && "Access-Request".equals(log.getRequestPayload().get("code"))));
        } finally {
            server.stop();
        }
    }

    @Test
    void wrongPasswordSceneReturnsReject() throws Exception {
        int port = freePort();
        RadiusProtocolServer server = new RadiusProtocolServer(server(port));
        applyScenes(server);
        server.start();

        try (DatagramSocket client = new DatagramSocket()) {
            client.setSoTimeout(5000);
            byte[] requestAuthenticator = random16();
            byte[] request = buildPacket(RadiusConstants.ACCESS_REQUEST, 7, requestAuthenticator,
                    attr(RadiusConstants.ATTR_USER_NAME, "bob"),
                    attr(RadiusConstants.ATTR_USER_PASSWORD, "whatever".getBytes(StandardCharsets.ISO_8859_1)));
            client.send(new DatagramPacket(request, request.length,
                    InetAddress.getByName("127.0.0.1"), port));

            byte[] buffer = new byte[4096];
            DatagramPacket response = new DatagramPacket(buffer, buffer.length);
            client.receive(response);

            RadiusPacket parsed = RadiusPacketCodec.decode(Arrays.copyOf(response.getData(), response.getLength()));
            assertEquals(RadiusConstants.ACCESS_REJECT, parsed.getCode());
            assertEquals(7, parsed.getIdentifier());
        } finally {
            server.stop();
        }
    }

    @Test
    void accountingRequestReturnsAccountingResponse() throws Exception {
        int port = freePort();
        RadiusProtocolServer server = new RadiusProtocolServer(server(port));
        applyScenes(server);
        server.start();

        try (DatagramSocket client = new DatagramSocket()) {
            client.setSoTimeout(5000);
            byte[] requestAuthenticator = random16();
            byte[] request = buildPacket(RadiusConstants.ACCOUNTING_REQUEST, 9, requestAuthenticator,
                    attr(RadiusConstants.ATTR_ACCT_STATUS_TYPE, "1"),
                    attr(RadiusConstants.ATTR_USER_NAME, "alice"));
            client.send(new DatagramPacket(request, request.length,
                    InetAddress.getByName("127.0.0.1"), port));

            byte[] buffer = new byte[4096];
            DatagramPacket response = new DatagramPacket(buffer, buffer.length);
            client.receive(response);

            RadiusPacket parsed = RadiusPacketCodec.decode(Arrays.copyOf(response.getData(), response.getLength()));
            assertEquals(RadiusConstants.ACCOUNTING_RESPONSE, parsed.getCode());
            assertEquals(9, parsed.getIdentifier());
        } finally {
            server.stop();
        }
    }

    @Test
    void endpointMissSilentlyDrops() throws Exception {
        int port = freePort();
        RadiusProtocolServer server = new RadiusProtocolServer(server(port));
        applyScenes(server);
        server.start();

        try (DatagramSocket client = new DatagramSocket()) {
            client.setSoTimeout(1500);
            byte[] requestAuthenticator = random16();
            byte[] request = buildPacket(RadiusConstants.STATUS_SERVER, 3, requestAuthenticator);
            client.send(new DatagramPacket(request, request.length,
                    InetAddress.getByName("127.0.0.1"), port));
            byte[] buffer = new byte[4096];
            DatagramPacket response = new DatagramPacket(buffer, buffer.length);
            assertNull(receiveQuietly(client, response));
        } finally {
            server.stop();
        }
    }

    private byte[] receiveQuietly(DatagramSocket client, DatagramPacket packet) throws Exception {
        try {
            client.receive(packet);
            return packet.getData();
        } catch (java.net.SocketTimeoutException e) {
            return null;
        }
    }

    private void applyScenes(RadiusProtocolServer server) {
        EndpointEntity access = new EndpointEntity();
        access.setId(1L);
        access.setName("access");
        access.setRoute(values("code", "Access-Request"));

        SceneEntity accept = new SceneEntity();
        accept.setId(11L);
        accept.setEndpointId(1L);
        accept.setName("alice-accept");
        accept.setPriority(10);
        accept.setCondition(values("attributes", values("User-Name", "alice")));
        accept.setResponsePayload(values("code", "Access-Accept", "reply_message", "Welcome alice",
                "session_timeout", 3600));

        SceneEntity reject = new SceneEntity();
        reject.setId(12L);
        reject.setEndpointId(1L);
        reject.setName("default-reject");
        reject.setPriority(0);
        reject.setCondition(new LinkedHashMap<String, Object>());
        reject.setResponsePayload(values("code", "Access-Reject"));

        EndpointEntity accounting = new EndpointEntity();
        accounting.setId(2L);
        accounting.setName("accounting");
        accounting.setRoute(values("code", "Accounting-Request"));

        SceneEntity acctOk = new SceneEntity();
        acctOk.setId(21L);
        acctOk.setEndpointId(2L);
        acctOk.setName("ok");
        acctOk.setPriority(0);
        acctOk.setCondition(new LinkedHashMap<String, Object>());
        acctOk.setResponsePayload(values("code", "Accounting-Response"));

        Map<Long, List<SceneEntity>> scenes = new LinkedHashMap<>();
        scenes.put(1L, Arrays.asList(accept, reject));
        scenes.put(2L, Collections.singletonList(acctOk));
        server.apply(Arrays.asList(access, accounting), scenes);
    }

    private ServerEntity server(int port) {
        ServerEntity server = new ServerEntity();
        server.setId(1L);
        server.setName("radius-loop");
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

    private RadiusAttribute attr(int type, String value) {
        return new RadiusAttribute(type, value.getBytes(StandardCharsets.UTF_8));
    }

    private RadiusAttribute attr(int type, byte[] value) {
        return new RadiusAttribute(type, value);
    }

    private byte[] buildPacket(int code, int identifier, byte[] authenticator, RadiusAttribute... attributes) {
        int length = 20;
        for (RadiusAttribute attribute : attributes) {
            length += 2 + attribute.getValue().length;
        }
        byte[] data = new byte[length];
        data[0] = (byte) code;
        data[1] = (byte) identifier;
        data[2] = (byte) (length >> 8);
        data[3] = (byte) length;
        System.arraycopy(authenticator, 0, data, 4, 16);
        int position = 20;
        for (RadiusAttribute attribute : attributes) {
            data[position++] = (byte) attribute.getType();
            data[position++] = (byte) (attribute.getValue().length + 2);
            System.arraycopy(attribute.getValue(), 0, data, position, attribute.getValue().length);
            position += attribute.getValue().length;
        }
        return data;
    }

    private boolean verifyAuthenticator(byte[] response, byte[] requestAuthenticator) throws Exception {
        byte[] copy = Arrays.copyOf(response, response.length);
        System.arraycopy(requestAuthenticator, 0, copy, 4, 16);
        MessageDigest digest = MessageDigest.getInstance("MD5");
        digest.update(copy);
        digest.update(SECRET.getBytes(StandardCharsets.UTF_8));
        byte[] expected = digest.digest();
        byte[] actual = Arrays.copyOfRange(response, 4, 20);
        return MessageDigest.isEqual(expected, actual);
    }

    private String attrValue(RadiusPacket packet, int type) {
        for (RadiusAttribute attribute : packet.getAttributes()) {
            if (attribute.getType() == type) {
                return attribute.valueAsString();
            }
        }
        return null;
    }

    private byte[] random16() {
        byte[] bytes = new byte[16];
        new java.security.SecureRandom().nextBytes(bytes);
        return bytes;
    }

    private Map<String, Object> values(Object... values) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) result.put((String) values[i], values[i + 1]);
        return result;
    }
}
