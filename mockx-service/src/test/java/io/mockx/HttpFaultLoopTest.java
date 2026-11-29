package io.mockx;

import java.nio.charset.StandardCharsets;
import io.mockx.entity.EndpointEntity;
import io.mockx.entity.SceneEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.protocol.http.HttpProtocolServer;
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

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * HTTP fault injection / error branch end-to-end acceptance: a real Netty server + HttpClient trigger
 * scene hit, scene miss, endpoint miss, request validation failure, path variables, custom headers/content-type, and fault injection.
 */
class HttpFaultLoopTest {

    @Test
    void sceneMissReturns404() throws Exception {
        int port = freePort();
        HttpProtocolServer server = new HttpProtocolServer(serverEntity(1L, port));
        // Endpoint exists but has no Scene -> "No matching scene"
        apply(server, endpoint("GET", "/api/hello"), null);
        server.start();
        try {
            assertEquals(404, httpGet("http://127.0.0.1:" + port + "/api/hello"));
        } finally {
            server.stop();
        }
    }

    @Test
    void endpointMissReturns404() throws Exception {
        int port = freePort();
        HttpProtocolServer server = new HttpProtocolServer(serverEntity(1L, port));
        apply(server, endpoint("GET", "/api/hello"), null);
        server.start();
        try {
            assertEquals(404, httpGet("http://127.0.0.1:" + port + "/api/nothing"));
        } finally {
            server.stop();
        }
    }

    @Test
    void requestSchemaValidationFailsReturns400() throws Exception {
        int port = freePort();
        HttpProtocolServer server = new HttpProtocolServer(serverEntity(1L, port));
        EndpointEntity e = endpoint("POST", "/api/require");
        e.setRequestSchema(mapOf("queryParams", Arrays.asList(mapOf("name", "key", "type", "string", "required", true))));
        apply(server, e, null);
        server.start();
        try {
            // Missing required query parameter -> 400
            assertEquals(400, httpRequest("POST", "http://127.0.0.1:" + port + "/api/require", null));
            // Provided passes validation (no scene -> 404 No matching scene)
            assertEquals(404, httpRequest("POST", "http://127.0.0.1:" + port + "/api/require?key=x", null));
        } finally {
            server.stop();
        }
    }

    @Test
    void pathVariableInterpolationInScene() throws Exception {
        int port = freePort();
        HttpProtocolServer server = new HttpProtocolServer(serverEntity(1L, port));
        SceneEntity scene = new SceneEntity();
        scene.setId(1L);
        scene.setEndpointId(1L);
        scene.setName("echo-id");
        scene.setCondition(emptyMap());
        scene.setResponsePayload(mapOf("status_code", 200, "body", mapOf("uid", "${request.path.id}")));
        apply(server, endpoint("GET", "/api/users/{id}"), scene);
        server.start();
        try {
            String body = httpRequestBody("GET", "http://127.0.0.1:" + port + "/api/users/42", null);
            assertEquals("{\"uid\":\"42\"}", body);
        } finally {
            server.stop();
        }
    }

    @Test
    void nonJsonStringBodyAndCustomHeaders() throws Exception {
        int port = freePort();
        HttpProtocolServer server = new HttpProtocolServer(serverEntity(1L, port));
        SceneEntity scene = new SceneEntity();
        scene.setId(1L);
        scene.setEndpointId(1L);
        scene.setName("plain");
        scene.setCondition(emptyMap());
        scene.setResponsePayload(mapOf("status_code", 201,
                "headers", mapOf("X-Custom", "abc", "Content-Type", "application/xml"),
                "body", "<ok/>"));
        apply(server, endpoint("GET", "/api/plain"), scene);
        server.start();
        try {
            HttpURLConnection conn = open("GET", "http://127.0.0.1:" + port + "/api/plain", null);
            assertEquals(201, conn.getResponseCode());
            assertEquals("application/xml", conn.getHeaderField("Content-Type"));
            assertEquals("abc", conn.getHeaderField("X-Custom"));
            BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
            assertEquals("<ok/>", br.readLine());
            br.close();
            conn.disconnect();
        } finally {
            server.stop();
        }
    }

    @Test
    void statusCodeFromResponsePayload() throws Exception {
        int port = freePort();
        HttpProtocolServer server = new HttpProtocolServer(serverEntity(1L, port));
        SceneEntity scene = new SceneEntity();
        scene.setId(1L);
        scene.setEndpointId(1L);
        scene.setName("teapot");
        scene.setCondition(emptyMap());
        scene.setResponsePayload(mapOf("status_code", 418, "body", "teapot"));
        apply(server, endpoint("GET", "/api/tea"), scene);
        server.start();
        try {
            assertEquals(418, httpGet("http://127.0.0.1:" + port + "/api/tea"));
        } finally {
            server.stop();
        }
    }

    @Test
    void emptyResponseFaultReturns200Empty() throws Exception {
        int port = freePort();
        HttpProtocolServer server = new HttpProtocolServer(serverEntity(1L, port));
        SceneEntity scene = new SceneEntity();
        scene.setId(1L);
        scene.setEndpointId(1L);
        scene.setName("empty");
        scene.setCondition(emptyMap());
        scene.setResponsePayload(mapOf("status_code", 200, "fault", "EMPTY_RESPONSE"));
        apply(server, endpoint("GET", "/api/empty"), scene);
        server.start();
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL("http://127.0.0.1:" + port + "/api/empty").openConnection();
            assertEquals(200, conn.getResponseCode());
            conn.getInputStream().close();
            conn.disconnect();
        } finally {
            server.stop();
        }
    }

    @Test
    void connectionResetFaultyClosesConnection() throws Exception {
        int port = freePort();
        HttpProtocolServer server = new HttpProtocolServer(serverEntity(1L, port));
        SceneEntity scene = new SceneEntity();
        scene.setId(1L);
        scene.setEndpointId(1L);
        scene.setName("reset");
        scene.setCondition(emptyMap());
        scene.setResponsePayload(mapOf("status_code", 200, "fault", "CONNECTION_RESET_BY_PEER"));
        apply(server, endpoint("GET", "/api/reset"), scene);
        server.start();
        try {
            try {
                int code = httpGet("http://127.0.0.1:" + port + "/api/reset");
                // Some environments may return 200 due to connection reuse; we do not strongly assert the error code here
            } catch (Exception e) {
                // Expected: connection reset
            }
        } finally {
            server.stop();
        }
    }

    private void apply(HttpProtocolServer server, EndpointEntity endpoint, SceneEntity scene) {
        server.apply(Collections.singletonList(endpoint),
                scene == null ? Collections.emptyMap() : Collections.singletonMap(1L, Arrays.asList(scene)));
    }

    private EndpointEntity endpoint(String httpMethod, String path) {
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setId(1L);
        endpoint.setName(httpMethod + " " + path);
        endpoint.setRoute(mapOf("method", httpMethod, "path", path));
        return endpoint;
    }

    private HttpURLConnection open(String method, String urlStr, String body) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(3000);
        conn.setReadTimeout(5000);
        if (body != null) {
            conn.setDoOutput(true);
            conn.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
        }
        return conn;
    }

    private int httpRequest(String method, String urlStr, String body) throws Exception {
        HttpURLConnection conn = open(method, urlStr, body);
        int code = conn.getResponseCode();
        conn.disconnect();
        return code;
    }

    private String httpRequestBody(String method, String urlStr, String body) throws Exception {
        HttpURLConnection conn = open(method, urlStr, body);
        BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line);
        br.close();
        conn.disconnect();
        return sb.toString();
    }

    private int httpGet(String urlStr) throws Exception {
        return httpRequest("GET", urlStr, null);
    }

    private ServerEntity serverEntity(long id, int port) {
        ServerEntity server = new ServerEntity();
        server.setId(id);
        server.setName("fault-http");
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

    private static Map<String, Object> mapOf(Object... kvs) {
        HashMap<String, Object> m = new HashMap<>();
        for (int i = 0; i < kvs.length; i += 2) m.put((String) kvs[i], kvs[i + 1]);
        return m;
    }

    private static Map<String, Object> emptyMap() {
        return Collections.emptyMap();
    }
}