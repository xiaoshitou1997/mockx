package io.mockx;

import io.mockx.entity.EndpointEntity;
import io.mockx.entity.SceneEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.protocol.coap.CoapProtocolServer;
import org.eclipse.californium.core.CoapClient;
import org.eclipse.californium.core.CoapResponse;
import org.junit.jupiter.api.Test;

import java.net.ServerSocket;
import java.util.Collections;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class CoapMockLoopTest {

    @Test
    void coapMockReturnsSceneResponse() throws Exception {
        int port = freePort();
        CoapProtocolServer server = new CoapProtocolServer(server(port));
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setId(1L);
        endpoint.setServerId(1L);
        endpoint.setName("temperature");
        endpoint.setRoute(mapOf("method", "GET", "path", "/sensors/temperature"));
        SceneEntity scene = new SceneEntity();
        scene.setId(1L);
        scene.setEndpointId(1L);
        scene.setName("default");
        scene.setCondition(Collections.emptyMap());
        scene.setResponsePayload(mapOf("status_code", 205, "body", mapOf("value", 22.5)));
        server.apply(Collections.singletonList(endpoint), Collections.singletonMap(1L, Collections.singletonList(scene)));
        server.start();
        try {
            CoapResponse response = new CoapClient("coap://127.0.0.1:" + port + "/sensors/temperature").get();
            assertNotNull(response);
            assertEquals("{\"value\":22.5}", response.getResponseText());
        } finally {
            server.stop();
        }
    }

    private static ServerEntity server(int port) {
        ServerEntity server = new ServerEntity();
        server.setId(1L); server.setName("coap"); server.setHost("127.0.0.1"); server.setPort(port);
        return server;
    }

    private static HashMap<String, Object> mapOf(Object... entries) {
        HashMap<String, Object> result = new HashMap<>();
        for (int i = 0; i < entries.length; i += 2) result.put((String) entries[i], entries[i + 1]);
        return result;
    }

    private static int freePort() throws Exception {
        try (ServerSocket socket = new ServerSocket(0)) { return socket.getLocalPort(); }
    }
}
