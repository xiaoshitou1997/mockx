package io.mockx;

import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.SceneEntity;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.service.protocol.http.HttpProtocolServer;
import io.mockx.service.service.protocol.log.RequestLogEvent;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.ServerSocket;
import java.net.URL;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

class HttpMockLoopTest {

    @Test
    void httpMockReturnsSceneResponse() throws Exception {
        int port = freePort();
        HttpProtocolServer server = new HttpProtocolServer(serverEntity(1L, "test-http", port));
        List<RequestLogEvent> requestLogs = new CopyOnWriteArrayList<>();
        server.setRequestLogSink(requestLogs::add);
        applySnapshot(server);
        server.start();
        try {
            int matched = httpGet("http://127.0.0.1:" + port + "/api/hello?name=mockx");
            assertThat(matched).isEqualTo(200);

            int fallback = httpGet("http://127.0.0.1:" + port + "/api/hello");
            assertThat(fallback).isEqualTo(200);

            int notFound = httpGet("http://127.0.0.1:" + port + "/nope");
            assertThat(notFound).isEqualTo(404);
            assertThat(requestLogs.size()).isEqualTo(3);
            assertThat(requestLogs.stream().anyMatch(log -> log.getStatus() == RequestLogStatusEnum.MATCHED)).isTrue();
            assertThat(requestLogs.stream().allMatch(log -> log.getRequestPayload().containsKey("route"))).isTrue();
        } finally {
            server.stop();
        }
    }

    @Test
    void httpMockCanRestartOnTheSamePort() throws Exception {
        int port = freePort();
        HttpProtocolServer server = new HttpProtocolServer(serverEntity(2L, "restart-http", port));
        applySnapshot(server);
        server.start();
        server.stop();
        try {
            server.start();
            assertThat(httpGet("http://127.0.0.1:" + port + "/api/hello")).isEqualTo(200);
        } finally {
            server.stop();
        }
    }

    private String httpGetBody(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(3000);
        conn.setReadTimeout(3000);
        BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) {
            sb.append(line);
        }
        br.close();
        conn.disconnect();
        return sb.toString();
    }

    private int httpGet(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(3000);
        conn.setReadTimeout(3000);
        int code = conn.getResponseCode();
        conn.disconnect();
        return code;
    }

    private static Map<String, Object> mapOf(Object... kvs) {
        HashMap<String, Object> m = new HashMap<>();
        for (int i = 0; i < kvs.length; i += 2) {
            m.put((String) kvs[i], kvs[i + 1]);
        }
        return m;
    }

    private void applySnapshot(HttpProtocolServer server) {
        SceneEntity normal = new SceneEntity();
        normal.setId(1L);
        normal.setEndpointId(1L);
        normal.setName("hello-mockx");
        normal.setCondition(mapOf(
                "route", mapOf("method", "GET", "path", "/api/hello"),
                "query_params", mapOf("name", "mockx")));
        normal.setResponsePayload(mapOf("status_code", 200, "body", mapOf("msg", "hello mockx")));

        SceneEntity defaultScene = new SceneEntity();
        defaultScene.setId(2L);
        defaultScene.setEndpointId(1L);
        defaultScene.setName("default");
        defaultScene.setCondition(Collections.emptyMap());
        defaultScene.setResponsePayload(mapOf("status_code", 200, "body", mapOf("msg", "default")));

        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setId(1L);
        endpoint.setName("hello");
        endpoint.setRoute(mapOf("method", "GET", "path", "/api/hello"));

        server.apply(Collections.singletonList(endpoint),
                Collections.singletonMap(1L, Arrays.asList(normal, defaultScene)));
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
}
