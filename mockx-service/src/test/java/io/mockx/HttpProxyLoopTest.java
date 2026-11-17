package io.mockx;

import com.sun.net.httpserver.HttpServer;
import io.mockx.entity.EndpointEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.protocol.http.HttpProtocolServer;
import org.junit.jupiter.api.Test;

import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HttpProxyLoopTest {

    @Test
    void proxiesUnmatchedRequests() throws Exception {
        HttpServer upstream = HttpServer.create(new InetSocketAddress(0), 0);
        upstream.createContext("/users", exchange -> {
            byte[] body = "upstream".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("X-Upstream", "yes");
            exchange.sendResponseHeaders(201, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        upstream.start();
        int port = freePort();
        HttpProtocolServer server = new HttpProtocolServer(serverEntity(port));
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setId(1L);
        endpoint.setServerId(1L);
        endpoint.setName("proxy");
        endpoint.setRoute(mapOf("method", "GET", "path", "/users", "proxyBaseUrl",
                "http://127.0.0.1:" + upstream.getAddress().getPort()));
        server.apply(Collections.singletonList(endpoint), Collections.singletonMap(1L, Collections.emptyList()));
        server.start();
        try {
            HttpURLConnection connection = (HttpURLConnection) new URL("http://127.0.0.1:" + port + "/users?id=1").openConnection();
            assertEquals(201, connection.getResponseCode());
            assertEquals("yes", connection.getHeaderField("X-Upstream"));
        } finally {
            server.stop();
            upstream.stop(0);
        }
    }

    private static ServerEntity serverEntity(int port) {
        ServerEntity server = new ServerEntity();
        server.setId(1L);
        server.setName("proxy");
        server.setHost("127.0.0.1");
        server.setPort(port);
        return server;
    }

    private static HashMap<String, Object> mapOf(Object... values) {
        HashMap<String, Object> result = new HashMap<>();
        for (int i = 0; i < values.length; i += 2) result.put((String) values[i], values[i + 1]);
        return result;
    }

    private static int freePort() throws Exception {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }
}
