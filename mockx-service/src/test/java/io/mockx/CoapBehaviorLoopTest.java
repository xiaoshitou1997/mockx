package io.mockx;

import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.SceneEntity;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.service.protocol.coap.CoapProtocolServer;
import io.mockx.service.service.protocol.log.RequestLogEvent;
import org.eclipse.californium.core.CoapClient;
import org.eclipse.californium.core.CoapResponse;
import org.eclipse.californium.core.coap.CoAP;
import org.eclipse.californium.core.coap.MediaTypeRegistry;
import org.junit.jupiter.api.Test;

import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CoapBehaviorLoopTest {

    private final List<RequestLogEvent> records = new ArrayList<>();

    @Test
    void methodWithoutMatchingEndpointReturnsNotFoundAndRecordsMiss() throws Exception {
        int port = freePort();
        CoapProtocolServer server = startServer(port, endpoint(1L, "GET", "/known"),
                scene(1L, 1L, mapOf("status_code", 205, "body", mapOf("ok", true))));
        try {
            CoapResponse response = new CoapClient("coap://127.0.0.1:" + port + "/known")
                    .post("{\"a\":1}", MediaTypeRegistry.APPLICATION_JSON);
            assertThat(response).isNotNull();
            assertThat(response.getCode()).isEqualTo(CoAP.ResponseCode.NOT_FOUND);
            assertThat(records).anyMatch(e -> e.getStatus().name().equals("ENDPOINT_MISS"));
        } finally {
            server.stop();
        }
    }

    @Test
    void sceneMissReturnsNotFound() throws Exception {
        int port = freePort();
        EndpointEntity endpoint = endpoint(1L, "GET", "/gated");
        SceneEntity scene = scene(1L, 1L, mapOf("status_code", 205, "body", mapOf("v", 1)));
        scene.setCondition(mapOf("query_params", mapOf("token", "secret")));
        CoapProtocolServer server = startServer(port, endpoint, scene);
        try {
            CoapResponse response = new CoapClient("coap://127.0.0.1:" + port + "/gated").get();
            assertThat(response).isNotNull();
            assertThat(response.getCode()).isEqualTo(CoAP.ResponseCode.NOT_FOUND);
            assertThat(records).anyMatch(e -> e.getStatus().name().equals("SCENE_MISS"));
        } finally {
            server.stop();
        }
    }

    @Test
    void malformedJsonBodyReturnsBadRequest() throws Exception {
        int port = freePort();
        CoapProtocolServer server = startServer(port, endpoint(1L, "POST", "/echo"),
                scene(1L, 1L, mapOf("status_code", 205, "body", mapOf("v", 1))));
        try {
            CoapResponse response = new CoapClient("coap://127.0.0.1:" + port + "/echo")
                    .post("not-json{{{", MediaTypeRegistry.TEXT_PLAIN);
            assertThat(response).isNotNull();
            assertThat(response.getCode()).isEqualTo(CoAP.ResponseCode.BAD_REQUEST);
            assertThat(records).anyMatch(e -> e.getStatus().name().equals("ERROR"));
        } finally {
            server.stop();
        }
    }

    @Test
    void faultInjectionReturnsServerError() throws Exception {
        int port = freePort();
        CoapProtocolServer server = startServer(port, endpoint(1L, "PUT", "/flaky"),
                scene(1L, 1L, mapOf("status_code", 200, "fault", "CONNECTION_RESET_BY_PEER",
                        "body", mapOf("v", 1))));
        try {
            CoapResponse response = new CoapClient("coap://127.0.0.1:" + port + "/flaky")
                    .put("{\"a\":1}", MediaTypeRegistry.APPLICATION_JSON);
            assertThat(response).isNotNull();
            assertThat(response.getCode()).isEqualTo(CoAP.ResponseCode.INTERNAL_SERVER_ERROR);
            assertThat(records).anyMatch(e -> e.getErrorMessage() != null && e.getErrorMessage().startsWith("fault:"));
        } finally {
            server.stop();
        }
    }

    @Test
    void statusCodesMapToCoapResponseCodes() throws Exception {
        int port = freePort();
        CoapProtocolServer server = startServer(port, endpoint(1L, "POST", "/created"),
                scene(1L, 1L, mapOf("status_code", 201, "body", "plain-text-body")));
        try {
            CoapResponse response = new CoapClient("coap://127.0.0.1:" + port + "/created")
                    .post("{\"x\":1}", MediaTypeRegistry.APPLICATION_JSON);
            assertThat(response).isNotNull();
            assertThat(response.getCode()).isEqualTo(CoAP.ResponseCode.CREATED);
            assertThat(response.getResponseText()).isEqualTo("plain-text-body");
        } finally {
            server.stop();
        }
    }

    @Test
    void deleteMethodRoutedAndRecorded() throws Exception {
        int port = freePort();
        CoapProtocolServer server = startServer(port, endpoint(1L, "DELETE", "/item"),
                scene(1L, 1L, mapOf("status_code", 404, "body", mapOf("gone", true))));
        try {
            CoapResponse response = new CoapClient("coap://127.0.0.1:" + port + "/item").delete();
            assertThat(response).isNotNull();
            assertThat(response.getCode()).isEqualTo(CoAP.ResponseCode.NOT_FOUND);
            assertThat(records).anyMatch(e -> e.getStatus().name().equals("MATCHED"));
        } finally {
            server.stop();
        }
    }

    private CoapProtocolServer startServer(int port, EndpointEntity endpoint, SceneEntity scene) {
        CoapProtocolServer server = new CoapProtocolServer(server(port));
        server.setRequestLogSink(records::add);
        server.apply(Collections.singletonList(endpoint),
                Collections.singletonMap(endpoint.getId(), Collections.singletonList(scene)));
        server.start();
        return server;
    }

    private static EndpointEntity endpoint(long id, String method, String path) {
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setId(id);
        endpoint.setServerId(1L);
        endpoint.setName(method + " " + path);
        endpoint.setRoute(mapOf("method", method, "path", path));
        return endpoint;
    }

    private static SceneEntity scene(long id, long endpointId, HashMap<String, Object> payload) {
        SceneEntity scene = new SceneEntity();
        scene.setId(id);
        scene.setEndpointId(endpointId);
        scene.setName("default");
        scene.setCondition(Collections.emptyMap());
        scene.setResponsePayload(payload);
        return scene;
    }

    private static ServerEntity server(int port) {
        ServerEntity server = new ServerEntity();
        server.setId(1L); server.setName("coap-behavior"); server.setHost("127.0.0.1"); server.setPort(port);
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
