package io.mockx.protocol;

import io.mockx.entity.ServerEntity;
import io.netty.handler.ssl.SslContext;
import io.mockx.util.TestSelfSignedCertificate;
import org.junit.jupiter.api.Test;

import java.util.Base64;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TlsSupportTest {

    private static final String PEM_CERT =
            "-----BEGIN CERTIFICATE-----\nMIIBdzCB1QIBATANBgkqhkiG9w0BAQ0FADAvMS0wKwYDVQQDHjQAbQBvAGMAawB4\n-----END CERTIFICATE-----";

    @Test
    void sslContextReturnsNullWhenTlsDisabled() throws Exception {
        ServerEntity server = new ServerEntity();
        server.setTlsEnabled(false);
        assertNull(TlsSupport.sslContext(server));
    }

    @Test
    void sslContextReturnsNullWhenTlsNull() throws Exception {
        ServerEntity server = new ServerEntity();
        server.setTlsEnabled(null);
        assertNull(TlsSupport.sslContext(server));
    }

    @Test
    void sslContextBuildsWhenTlsEnabledWithValidPem() throws Exception {
        TestSelfSignedCertificate ssc = new TestSelfSignedCertificate("localhost");
        java.security.cert.X509Certificate cert = ssc.cert();
        java.security.PrivateKey key = ssc.key();
        String certPem = "-----BEGIN CERTIFICATE-----\n"
                + Base64.getMimeEncoder().encodeToString(cert.getEncoded())
                + "\n-----END CERTIFICATE-----";
        String keyPem = "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder().encodeToString(key.getEncoded())
                + "\n-----END PRIVATE KEY-----";

        ServerEntity server = new ServerEntity();
        server.setTlsEnabled(true);
        server.setCertPem(certPem);
        server.setKeyPem(keyPem);

        SslContext ctx = TlsSupport.sslContext(server);
        assertNotNull(ctx);
        assertTrue(ctx.isServer());
    }

    @Test
    void decodePemReturnsEmptyForNull() {
        assertEquals(0, TlsSupport.decodePem(null).length);
    }

    @Test
    void decodePemPassesThroughBeginPem() {
        byte[] result = TlsSupport.decodePem(PEM_CERT);
        assertArrayEquals(PEM_CERT.getBytes(StandardCharsets.UTF_8), result);
    }

    @Test
    void decodePemDecodesBase64EncodedPem() {
        String pem = PEM_CERT.substring("-----BEGIN CERTIFICATE-----\n".length(),
                PEM_CERT.indexOf("\n-----END CERTIFICATE-----"));
        String base64 = Base64.getEncoder().encodeToString(pem.getBytes(StandardCharsets.UTF_8));
        byte[] result = TlsSupport.decodePem(base64);
        assertArrayEquals(pem.getBytes(StandardCharsets.UTF_8), result);
    }
}
