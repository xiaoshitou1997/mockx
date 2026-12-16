package io.mockx.service.service.protocol;

import io.mockx.service.entity.ServerEntity;
import io.netty.handler.ssl.SslContext;
import io.mockx.service.util.TestSelfSignedCertificate;
import org.junit.jupiter.api.Test;

import java.util.Base64;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.service.protocol.TlsUtils;

class TlsUtilsTest {

    private static final String PEM_CERT =
            "-----BEGIN CERTIFICATE-----\nMIIBdzCB1QIBATANBgkqhkiG9w0BAQ0FADAvMS0wKwYDVQQDHjQAbQBvAGMAawB4\n-----END CERTIFICATE-----";

    @Test
    void sslContextReturnsNullWhenTlsDisabled() throws Exception {
        ServerEntity server = new ServerEntity();
        server.setTlsEnabled(false);
        assertThat(TlsUtils.buildSslContext(server)).isNull();
    }

    @Test
    void sslContextReturnsNullWhenTlsNull() throws Exception {
        ServerEntity server = new ServerEntity();
        server.setTlsEnabled(null);
        assertThat(TlsUtils.buildSslContext(server)).isNull();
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

        SslContext ctx = TlsUtils.buildSslContext(server);
        assertThat(ctx).isNotNull();
        assertThat(ctx.isServer()).isTrue();
    }

    @Test
    void decodePemReturnsEmptyForNull() {
        assertThat(TlsUtils.decodePem(null).length).isEqualTo(0);
    }

    @Test
    void decodePemPassesThroughBeginPem() {
        byte[] result = TlsUtils.decodePem(PEM_CERT);
        assertThat(result).containsExactly(PEM_CERT.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void decodePemDecodesBase64EncodedPem() {
        String pem = PEM_CERT.substring("-----BEGIN CERTIFICATE-----\n".length(),
                PEM_CERT.indexOf("\n-----END CERTIFICATE-----"));
        String base64 = Base64.getEncoder().encodeToString(pem.getBytes(StandardCharsets.UTF_8));
        byte[] result = TlsUtils.decodePem(base64);
        assertThat(result).containsExactly(pem.getBytes(StandardCharsets.UTF_8));
    }
}
