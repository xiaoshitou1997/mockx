package io.mockx.service.service.protocol;

import io.mockx.service.entity.ServerEntity;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;


public final class TlsUtils {

    private TlsUtils() {
    }

    public static SslContext buildSslContext(ServerEntity server) throws Exception {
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
