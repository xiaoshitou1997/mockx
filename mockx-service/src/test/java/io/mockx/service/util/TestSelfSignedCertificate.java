package io.mockx.service.util;

import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.Date;

public class TestSelfSignedCertificate {

    private final X509Certificate cert;
    private final PrivateKey key;

    public TestSelfSignedCertificate(String fqdn) {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048, new SecureRandom());
            KeyPair keyPair = generator.generateKeyPair();
            Date now = new Date();
            var builder = new JcaX509v3CertificateBuilder(
                    new org.bouncycastle.asn1.x500.X500Name("CN=" + fqdn),
                    BigInteger.valueOf(System.currentTimeMillis()),
                    new Date(now.getTime() - 60_000),
                    new Date(now.getTime() + 86_400_000L),
                    new org.bouncycastle.asn1.x500.X500Name("CN=" + fqdn),
                    keyPair.getPublic());
            var signer = new JcaContentSignerBuilder("SHA256withRSA")
                    .build(keyPair.getPrivate());
            this.cert = new JcaX509CertificateConverter().getCertificate(builder.build(signer));
            this.key = keyPair.getPrivate();
        } catch (Exception e) {
            throw new IllegalStateException("failed to generate self-signed certificate", e);
        }
    }

    public X509Certificate cert() {
        return cert;
    }

    public PrivateKey key() {
        return key;
    }

    public void delete() {
    }
}
