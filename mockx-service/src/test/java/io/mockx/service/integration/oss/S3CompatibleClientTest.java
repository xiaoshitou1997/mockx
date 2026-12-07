package io.mockx.service.integration.oss;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import io.mockx.common.error.ServiceException;
import io.mockx.service.config.OssProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.head;
import static com.github.tomakehurst.wiremock.client.WireMock.put;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import io.mockx.service.exception.OssErrorCodeEnum;
import io.mockx.service.integration.oss.S3CompatibleClient;

class S3CompatibleClientTest {

    private static final String BUCKET = "mockx";

    private WireMockServer objectStorage;

    @BeforeEach
    void startObjectStorage() {
        objectStorage = new WireMockServer(WireMockConfiguration.options().dynamicPort());
        objectStorage.start();
        objectStorage.stubFor(WireMock.get(urlPathEqualTo("/" + BUCKET))
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/xml")
                        .withBody("<LocationConstraint xmlns=\"http://s3.amazonaws.com/doc/2006-03-01/\">"
                                + "us-east-1</LocationConstraint>")));
    }

    @AfterEach
    void stopObjectStorage() {
        objectStorage.stop();
    }

    @Test
    void createsMissingBucketBeforeUploading() {
        objectStorage.stubFor(head(urlEqualTo("/" + BUCKET)).willReturn(aResponse().withStatus(404)));
        objectStorage.stubFor(put(urlEqualTo("/" + BUCKET)).willReturn(aResponse().withStatus(200)));
        objectStorage.stubFor(put(urlEqualTo("/" + BUCKET + "/uploads/file.txt"))
                .willReturn(aResponse().withStatus(200).withHeader("ETag", "\"mock-etag\"")));
        objectStorage.stubFor(WireMock.get(urlEqualTo("/" + BUCKET + "/uploads/file.txt"))
                .willReturn(aResponse().withStatus(200).withBody("hello")));

        client().put("uploads/file.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8));

        objectStorage.verify(WireMock.putRequestedFor(urlEqualTo("/" + BUCKET + "/uploads/file.txt")));
        objectStorage.verify(WireMock.getRequestedFor(urlEqualTo("/" + BUCKET + "/uploads/file.txt")));
    }

    @Test
    void doesNotCreateExistingBucket() {
        objectStorage.stubFor(head(urlEqualTo("/" + BUCKET)).willReturn(aResponse().withStatus(200)));
        objectStorage.stubFor(put(urlEqualTo("/" + BUCKET + "/uploads/file.txt"))
                .willReturn(aResponse().withStatus(200).withHeader("ETag", "\"mock-etag\"")));
        objectStorage.stubFor(WireMock.get(urlEqualTo("/" + BUCKET + "/uploads/file.txt"))
                .willReturn(aResponse().withStatus(200).withBody("hello")));

        client().put("uploads/file.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8));

        objectStorage.verify(0, WireMock.putRequestedFor(urlEqualTo("/" + BUCKET)));
    }

    @Test
    void readBackLengthMismatchIsReportedAsWriteFailure() {
        objectStorage.stubFor(head(urlEqualTo("/" + BUCKET)).willReturn(aResponse().withStatus(200)));
        objectStorage.stubFor(put(urlEqualTo("/" + BUCKET + "/uploads/file.txt"))
                .willReturn(aResponse().withStatus(200)));
        objectStorage.stubFor(WireMock.get(urlEqualTo("/" + BUCKET + "/uploads/file.txt"))
                .willReturn(aResponse().withStatus(200).withBody("truncated")));

        ServiceException ex = catchThrowableOfType(
                () -> client().put("uploads/file.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8)),
                ServiceException.class);

        assertThat(ex).isNotNull();
        assertThat(ex.getErrorCode()).isEqualTo(OssErrorCodeEnum.OSS_WRITE_FAILED);
    }

    @Test
    void readFailureIsReportedAsBusinessFailure() {
        objectStorage.stubFor(WireMock.get(urlEqualTo("/" + BUCKET + "/uploads/missing.txt"))
                .willReturn(aResponse().withStatus(404)));

        ServiceException ex = catchThrowableOfType(() -> client().get("uploads/missing.txt"), ServiceException.class);

        assertThat(ex).isNotNull();
        assertThat(ex.getErrorCode()).isEqualTo(OssErrorCodeEnum.OSS_READ_FAILED);
    }

    @Test
    void missingConfigurationIsReportedAsBusinessFailure() {
        OssProperties properties = properties();
        properties.setBucket(null);

        ServiceException ex = catchThrowableOfType(
                () -> new S3CompatibleClient(properties).put("uploads/file.txt", "text/plain", new byte[]{1}),
                ServiceException.class);

        assertThat(ex).isNotNull();
        assertThat(ex.getErrorCode()).isEqualTo(OssErrorCodeEnum.OSS_NOT_CONFIGURED);
    }

    private S3CompatibleClient client() {
        return new S3CompatibleClient(properties());
    }

    private OssProperties properties() {
        OssProperties properties = new OssProperties();
        properties.setEndpoint(objectStorage.baseUrl());
        properties.setAccessKey("access");
        properties.setSecretKey("secret");
        properties.setBucket(BUCKET);
        properties.setRegion("us-east-1");
        return properties;
    }
}
