package io.mockx.protocol;

import io.mockx.entity.ServerEntity;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * 集中处理 Server 证书/私钥 PEM（或 Base64 编码 PEM）→ Netty {@link SslContext} 的构建，
 * 供所有基于 Netty 的协议（HTTP / WebSocket / SSE / Diameter）复用。
 */
public final class TlsSupport {

    private TlsSupport() {
    }

    public static SslContext sslContext(ServerEntity server) throws Exception {
        if (!Boolean.TRUE.equals(server.getTlsEnabled())) {
            return null;
        }
        return SslContextBuilder.forServer(
                new ByteArrayInputStream(decodePem(server.getCertPem())),
                new ByteArrayInputStream(decodePem(server.getKeyPem()))).build();
    }

    public static byte[] decodePem(String pem) {
        if (pem == null) {
            return new byte[0];
        }
        String trimmed = pem.trim();
        if (trimmed.startsWith("-----BEGIN")) {
            return trimmed.getBytes(StandardCharsets.UTF_8);
        }
        return new String(Base64.getDecoder().decode(trimmed), StandardCharsets.UTF_8)
                .getBytes(StandardCharsets.UTF_8);
    }
}
