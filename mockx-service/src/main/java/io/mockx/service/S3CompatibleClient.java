package io.mockx.service;

import io.minio.MinioClient;
import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.RemoveObjectArgs;
import io.minio.PutObjectArgs;
import io.mockx.config.OssProperties;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

import org.springframework.util.StreamUtils;

@Service
public class S3CompatibleClient {
    private static final Logger log = LoggerFactory.getLogger(S3CompatibleClient.class);

    private final OssProperties properties;
    private final MinioClient minioClient;

    @Autowired
    public S3CompatibleClient(OssProperties properties) {
        this(properties, null);
    }

    S3CompatibleClient(OssProperties properties, MinioClient minioClient) {
        this.properties = properties;
        this.minioClient = minioClient;
    }

    public void put(String key, String contentType, byte[] bytes) {
        try {
            MinioClient client = client();
            ensureBucket(client);
            client.putObject(PutObjectArgs.builder()
                    .bucket(properties.getBucket())
                    .object(key)
                    .stream(new ByteArrayInputStream(bytes), bytes.length, -1)
                    .contentType(contentType)
                    .build());
        } catch (Exception e) {
            throw new ServiceException(MockxErrorCodeEnum.OSS_WRITE_FAILED, e.getMessage());
        }
    }

    private void ensureBucket(MinioClient client) throws Exception {
        if (!client.bucketExists(BucketExistsArgs.builder().bucket(properties.getBucket()).build())) {
            client.makeBucket(MakeBucketArgs.builder().bucket(properties.getBucket()).build());
        }
    }

    public void remove(String key) {
        try {
            client().removeObject(RemoveObjectArgs.builder()
                    .bucket(properties.getBucket())
                    .object(key)
                    .build());
        } catch (Exception e) {
            // 保留原始上传/解析错误给调用方，但清理失败必须记录（规范条款13：不吞异常）
            log.warn("S3 cleanup failed for object {}: {}", key, e.getMessage());
        }
    }

    public byte[] get(String key) {
        try (InputStream input = client().getObject(GetObjectArgs.builder()
                .bucket(properties.getBucket())
                .object(key)
                .build())) {
            return StreamUtils.copyToByteArray(input);
        } catch (Exception e) {
            throw new ServiceException(MockxErrorCodeEnum.OSS_READ_FAILED, e.getMessage());
        }
    }

    private MinioClient client() {
        String access = properties.getAccessKey();
        String secret = properties.getSecretKey();
        if (StringUtils.isBlank(properties.getBucket()) || StringUtils.isBlank(properties.getEndpoint()) || StringUtils.isBlank(access) || StringUtils.isBlank(secret))
            throw new ServiceException(MockxErrorCodeEnum.OSS_NOT_CONFIGURED);
        return minioClient != null ? minioClient : MinioClient.builder().endpoint(properties.getEndpoint()).credentials(access, secret).build();
    }
}
