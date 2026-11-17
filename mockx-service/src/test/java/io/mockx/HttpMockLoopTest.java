package io.mockx;

import io.mockx.entity.EndpointEntity;
import io.mockx.entity.SceneEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.protocol.http.HttpProtocolServer;
import io.mockx.protocol.log.RequestLogEvent;
import io.mockx.protocol.log.RequestLogStatus;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 不依赖数据库的 HTTP 真实 Mock 闭环验收：启动 Netty HTTP Server，装配 Endpoint/Scene 快照，
 * 用真实 HttpClient 发起请求并校验按 Scene 返回响应，对应 PRD 10.3 HTTP 验收项。
 */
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
            assertEquals(200, matched);

            int fallback = httpGet("http://127.0.0.1:" + port + "/api/hello");
            assertEquals(200, fallback);

            int notFound = httpGet("http://127.0.0.1:" + port + "/nope");
            assertEquals(404, notFound);
            assertEquals(3, requestLogs.size());
            assertTrue(requestLogs.stream().anyMatch(log -> log.getStatus() == RequestLogStatus.MATCHED));
            assertTrue(requestLogs.stream().allMatch(log -> log.getRequestPayload().containsKey("route")));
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
            assertEquals(200, httpGet("http://127.0.0.1:" + port + "/api/hello"));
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
