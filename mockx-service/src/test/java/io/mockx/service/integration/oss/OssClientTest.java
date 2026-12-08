package io.mockx.service.integration.oss;

import io.mockx.common.error.ServiceException;
import io.mockx.service.config.OssProperties;
import io.mockx.service.exception.OssErrorCodeEnum;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OssClientTest {

    private static final String BUCKET = "mockx";

    @Test
    void createsMissingBucketBeforeUploading() {
        S3Client s3 = mock(S3Client.class);
        when(s3.headBucket(anyHeadBucket())).thenThrow(NoSuchBucketException.builder().message("no bucket").build());
        when(s3.getObjectAsBytes(anyGetObject())).thenReturn(responseBytes("hello"));

        client(s3).put("uploads/file.txt", "text/plain", bytes("hello"));

        verify(s3).createBucket(anyCreateBucket());
        verify(s3).putObject(anyPutObject(), anyBody());
        verify(s3).getObjectAsBytes(anyGetObject());
    }

    @Test
    void doesNotCreateExistingBucket() {
        S3Client s3 = mock(S3Client.class);
        when(s3.getObjectAsBytes(anyGetObject())).thenReturn(responseBytes("hello"));

        client(s3).put("uploads/file.txt", "text/plain", bytes("hello"));

        verify(s3, never()).createBucket(anyCreateBucket());
        verify(s3).putObject(anyPutObject(), anyBody());
    }

    @Test
    void readBackLengthMismatchIsReportedAsWriteFailure() {
        S3Client s3 = mock(S3Client.class);
        when(s3.getObjectAsBytes(anyGetObject())).thenReturn(responseBytes("truncated"));

        ServiceException ex = catchThrowableOfType(
                () -> client(s3).put("uploads/file.txt", "text/plain", bytes("hello")),
                ServiceException.class);

        assertThat(ex).isNotNull();
        assertThat(ex.getErrorCode()).isEqualTo(OssErrorCodeEnum.OSS_WRITE_FAILED);
    }

    @Test
    void readFailureIsReportedAsBusinessFailure() {
        S3Client s3 = mock(S3Client.class);
        when(s3.getObjectAsBytes(anyGetObject())).thenThrow(NoSuchKeyException.builder().message("missing").build());

        ServiceException ex = catchThrowableOfType(() -> client(s3).get("uploads/missing.txt"), ServiceException.class);

        assertThat(ex).isNotNull();
        assertThat(ex.getErrorCode()).isEqualTo(OssErrorCodeEnum.OSS_READ_FAILED);
    }

    @Test
    void missingConfigurationIsReportedAsBusinessFailure() {
        S3Client s3 = mock(S3Client.class);
        OssProperties properties = properties();
        properties.setBucket(null);

        ServiceException ex = catchThrowableOfType(
                () -> new OssClient(s3, properties).put("uploads/file.txt", "text/plain", new byte[]{1}),
                ServiceException.class);

        assertThat(ex).isNotNull();
        assertThat(ex.getErrorCode()).isEqualTo(OssErrorCodeEnum.OSS_NOT_CONFIGURED);
        verifyNoInteractions(s3);
    }

    private OssClient client(S3Client s3) {
        return new OssClient(s3, properties());
    }

    private OssProperties properties() {
        OssProperties properties = new OssProperties();
        properties.setBucket(BUCKET);
        return properties;
    }

    private static Consumer<HeadBucketRequest.Builder> anyHeadBucket() {
        return ArgumentMatchers.any();
    }

    private static Consumer<CreateBucketRequest.Builder> anyCreateBucket() {
        return ArgumentMatchers.any();
    }

    private static Consumer<PutObjectRequest.Builder> anyPutObject() {
        return ArgumentMatchers.any();
    }

    private static Consumer<GetObjectRequest.Builder> anyGetObject() {
        return ArgumentMatchers.any();
    }

    private static RequestBody anyBody() {
        return ArgumentMatchers.any();
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static ResponseBytes<GetObjectResponse> responseBytes(String text) {
        return ResponseBytes.fromByteArray(
                GetObjectResponse.builder().build(), bytes(text));
    }
}
