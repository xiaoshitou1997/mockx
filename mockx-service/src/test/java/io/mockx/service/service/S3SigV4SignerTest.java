package io.mockx.service.service;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.service.S3SigV4Signer;

class S3SigV4SignerTest {

    private static final Instant FIXED_NOW = Instant.parse("2013-05-24T00:00:00Z");

    private final S3SigV4Signer signer = new S3SigV4Signer(
            "us-east-1", "AKIAIOSFODNN7EXAMPLE", "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY");

    @Test
    void matchesAwsDocumentedGetBucketLifecycleExample() {
        Map<String, String> headers = signer.signedHeaders("GET",
                URI.create("https://examplebucket.s3.amazonaws.com?lifecycle"), new byte[0], null, FIXED_NOW);

        assertThat(headers.get("Authorization")).isEqualTo(
                "AWS4-HMAC-SHA256 Credential=AKIAIOSFODNN7EXAMPLE/20130524/us-east-1/s3/aws4_request, "
                        + "SignedHeaders=host;x-amz-content-sha256;x-amz-date, "
                        + "Signature=fea454ca298b7da1c68078a5d1bdbfbbe0d65c699e0f91ac7a200a0136783543");
    }

    @Test
    void matchesAwsDocumentedPutObjectExample() {
        byte[] payload = "Welcome to Amazon S3.".getBytes(StandardCharsets.UTF_8);
        Map<String, String> headers = signer.signedHeaders("PUT",
                URI.create("https://examplebucket.s3.amazonaws.com/test%24file.text"), payload, null, FIXED_NOW);

        assertThat(headers.get("Authorization")).contains(
                "Credential=AKIAIOSFODNN7EXAMPLE/20130524/us-east-1/s3/aws4_request");
        assertThat(headers.get("x-amz-content-sha256"))
                .isEqualTo("44ce7dd67c959e0d3524ffac1771dfbba87d2b6b4b4e99e42034a8b803f8b072");
        assertThat(headers.get("Authorization")).contains("Signature=");
    }

    @Test
    void pathStyleEndpointKeepsPortInHostHeader() {
        Map<String, String> headers = signer.signedHeaders("PUT",
                URI.create("http://127.0.0.1:9000/mockx/uploads/file.txt"),
                "hello".getBytes(StandardCharsets.UTF_8), "text/plain", FIXED_NOW);

        assertThat(headers.get("host")).isEqualTo("127.0.0.1:9000");
        assertThat(headers.get("Authorization")).contains("SignedHeaders=content-type;host;x-amz-content-sha256;x-amz-date");
    }

    @Test
    void emptyPayloadHashesToSha256OfEmptyString() {
        Map<String, String> headers = signer.signedHeaders("DELETE",
                URI.create("http://127.0.0.1:9000/mockx/a.txt"), null, null, FIXED_NOW);

        assertThat(headers.get("x-amz-content-sha256"))
                .isEqualTo("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
    }

    @Test
    void signatureChangesWithPayloadAndKey() {
        URI uri = URI.create("http://127.0.0.1:9000/mockx/a.txt");
        String first = signer.signedHeaders("PUT", uri, "a".getBytes(StandardCharsets.UTF_8), null, FIXED_NOW)
                .get("Authorization");
        String second = signer.signedHeaders("PUT", uri, "b".getBytes(StandardCharsets.UTF_8), null, FIXED_NOW)
                .get("Authorization");
        String otherKey = new S3SigV4Signer("us-east-1", "AKIAIOSFODNN7EXAMPLE", "another-secret")
                .signedHeaders("PUT", uri, "a".getBytes(StandardCharsets.UTF_8), null, FIXED_NOW)
                .get("Authorization");

        assertThat(first).isNotEqualTo(second);
        assertThat(first).isNotEqualTo(otherKey);
    }
}