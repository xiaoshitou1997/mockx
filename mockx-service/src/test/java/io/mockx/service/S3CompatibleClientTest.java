package io.mockx.service;

import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.mockx.config.OssProperties;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class S3CompatibleClientTest {
    @Test
    void createsMissingBucketBeforeUploading() throws Exception {
        MinioClient minioClient = mock(MinioClient.class);
        when(minioClient.bucketExists(any(BucketExistsArgs.class))).thenReturn(false);

        new S3CompatibleClient(properties(), minioClient).put("uploads/file.txt", "text/plain", new byte[] {1});

        verify(minioClient).bucketExists(any(BucketExistsArgs.class));
        verify(minioClient).makeBucket(any(MakeBucketArgs.class));
        verify(minioClient).putObject(any());
    }

    @Test
    void doesNotCreateExistingBucket() throws Exception {
        MinioClient minioClient = mock(MinioClient.class);
        when(minioClient.bucketExists(any(BucketExistsArgs.class))).thenReturn(true);

        new S3CompatibleClient(properties(), minioClient).put("uploads/file.txt", "text/plain", new byte[] {1});

        verify(minioClient, never()).makeBucket(any(MakeBucketArgs.class));
        verify(minioClient).putObject(any());
    }

    private OssProperties properties() {
        OssProperties properties = new OssProperties();
        properties.setEndpoint("http://localhost:9000");
        properties.setAccessKey("access");
        properties.setSecretKey("secret");
        properties.setBucket("mockx");
        return properties;
    }
}
