package io.mockx;

import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.SceneEntity;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.service.protocol.log.RequestLogEvent;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import io.mockx.service.service.protocol.smpp.SmppProtocol;
import io.mockx.service.service.protocol.smpp.SmppMessageCodec;
import io.mockx.service.service.protocol.smpp.SmppPdu;
import io.mockx.service.service.protocol.smpp.SmppProtocolServer;
import io.mockx.service.service.protocol.smpp.SmppTestPdus;
import io.mockx.service.util.TestSelfSignedCertificate;
import org.junit.jupiter.api.Test;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

import static org.assertj.core.api.Assertions.assertThat;

class SmppMockLoopTest {

    @Test
    void smppClientBindsSubmitsReceivesDeliveryAndKeepsAlive() throws Exception {
        int port = freePort();
        SmppProtocolServer server = new SmppProtocolServer(server(port));
        List<RequestLogEvent> logs = new CopyOnWriteArrayList<>();
        server.setRequestLogSink(logs::add);
        applySubmitScene(server);
        server.start();

        try (Socket socket = new Socket("127.0.0.1", port)) {
            socket.setSoTimeout(5000);
            DataInputStream input = new DataInputStream(socket.getInputStream());
            DataOutputStream output = new DataOutputStream(socket.getOutputStream());

            write(output, SmppTestPdus.bind(1));
            SmppPdu bindResponse = read(input);
            assertThat(bindResponse.getCommandId()).isEqualTo(SmppProtocol.responseId(SmppProtocol.BIND_TRANSCEIVER));
            assertThat(bindResponse.getCommandStatus()).isEqualTo(SmppProtocol.ESME_ROK);

            List<Map<String, Object>> sessions = server.sessionsSnapshot();
            assertThat(sessions.size()).isEqualTo(1);
            assertThat(sessions.get(0).get("state")).isEqualTo("bound");

            write(output, SmppTestPdus.submit(2, "1069", "13800138000", "hello"));
            SmppPdu submitResponse = read(input);
            assertThat(SmppMessageCodec.decode(submitResponse).get("message_id")).isEqualTo("loop-message");

            SmppPdu delivery = read(input);
            assertThat(delivery.getCommandId()).isEqualTo(SmppProtocol.DELIVER_SM);
            Map<String, Object> deliveryFields = SmppMessageCodec.decode(delivery);
            assertThat(deliveryFields.get("short_message")).isEqualTo("delivery accepted");
            assertThat(deliveryFields.get("source_addr")).isEqualTo("13800138000");
            assertThat(deliveryFields.get("destination_addr")).isEqualTo("1069");
            write(output, new SmppPdu(SmppProtocol.responseId(SmppProtocol.DELIVER_SM), 0,
                    delivery.getSequenceNumber(), new byte[]{0}));

            write(output, SmppTestPdus.empty(SmppProtocol.ENQUIRE_LINK, 3));
            assertThat(read(input).getCommandId()).isEqualTo(SmppProtocol.responseId(SmppProtocol.ENQUIRE_LINK));
            assertThat(logs.stream().anyMatch(log -> log.getStatus() == RequestLogStatusEnum.MATCHED && "submit_sm".equals(log.getRequestPayload().get("command_id")))).isTrue();
        } finally {
            server.stop();
        }
    }

    @Test
    void smppsClientBindsOverTls() throws Exception {
        int port = freePort();
        TestSelfSignedCertificate certificate = new TestSelfSignedCertificate("localhost");
        ServerEntity entity = server(port);
        entity.setTlsEnabled(true);
        entity.setCertPem(pem("CERTIFICATE", certificate.cert().getEncoded()));
        entity.setKeyPem(pem("PRIVATE KEY", certificate.key().getEncoded()));
        SmppProtocolServer server = new SmppProtocolServer(entity);
        server.start();

        SSLContext sslContext = SSLContext.getInstance("TLS");
        sslContext.init(null, new TrustManager[]{trustAll()}, new SecureRandom());
        try (SSLSocket socket = (SSLSocket) sslContext.getSocketFactory().createSocket("127.0.0.1", port)) {
            socket.setSoTimeout(5000);
            socket.startHandshake();
            DataInputStream input = new DataInputStream(socket.getInputStream());
            DataOutputStream output = new DataOutputStream(socket.getOutputStream());
            write(output, SmppTestPdus.bind(1));
            assertThat(read(input).getCommandStatus()).isEqualTo(SmppProtocol.ESME_ROK);
        } finally {
            server.stop();
            certificate.delete();
        }
    }

    private void applySubmitScene(SmppProtocolServer server) {
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setId(1L);
        endpoint.setName("submit");
        endpoint.setRoute(values("command_id", "submit_sm"));

        Map<String, Object> delivery = values("short_message", "delivery accepted", "delay_ms", 10);
        SceneEntity scene = new SceneEntity();
        scene.setId(2L);
        scene.setEndpointId(1L);
        scene.setName("accepted");
        scene.setPriority(0);
        scene.setCondition(values("destination_addr", "13800138000"));
        scene.setResponsePayload(values("command_status", 0, "message_id", "loop-message",
                "deliver_sm", Collections.singletonList(delivery)));
        server.apply(Collections.singletonList(endpoint),
                Collections.singletonMap(1L, Collections.singletonList(scene)));
    }

    private ServerEntity server(int port) {
        ServerEntity server = new ServerEntity();
        server.setId(1L);
        server.setName("smpp-loop");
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

    private void write(DataOutputStream output, SmppPdu pdu) throws Exception {
        byte[] body = pdu.getBody() == null ? new byte[0] : pdu.getBody();
        output.writeInt(SmppProtocol.HEADER_LENGTH + body.length);
        output.writeInt(pdu.getCommandId());
        output.writeInt(pdu.getCommandStatus());
        output.writeInt(pdu.getSequenceNumber());
        output.write(body);
        output.flush();
    }

    private SmppPdu read(DataInputStream input) throws Exception {
        int length = input.readInt();
        int commandId = input.readInt();
        int status = input.readInt();
        int sequence = input.readInt();
        byte[] body = new byte[length - SmppProtocol.HEADER_LENGTH];
        input.readFully(body);
        return new SmppPdu(commandId, status, sequence, body);
    }

    private Map<String, Object> values(Object... values) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) result.put((String) values[i], values[i + 1]);
        return result;
    }

    private String pem(String type, byte[] value) {
        return "-----BEGIN " + type + "-----\n"
                + Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(value)
                + "\n-----END " + type + "-----";
    }

    private X509TrustManager trustAll() {
        return new X509TrustManager() {
            @Override
            public X509Certificate[] getAcceptedIssuers() {
                return new X509Certificate[0];
            }

            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType) {
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType) {
            }
        };
    }
}
