package io.mockx.service.integration.oss;

import io.mockx.service.config.OssProperties;
import io.mockx.common.error.ServiceException;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;

import java.util.concurrent.atomic.AtomicBoolean;
import io.mockx.service.exception.OssErrorCodeEnum;

/**
 * 对象存储集成出口门面：S3Client 由 spring-cloud-aws starter 官方装配（integration/oss 包外消费唯一入口，
 * 方法签名只认本方命名类型）。桶缺失自动建桶；写入带读回长度核验（外部成功标志不替代本方执行结果确认）。
 */
@Service
public class OssClient {

    private static final Logger log = LoggerFactory.getLogger(OssClient.class);

    private final S3Client s3Client;
    private final OssProperties properties;
    private final AtomicBoolean bucketEnsured = new AtomicBoolean(false);

    public OssClient(S3Client s3Client, OssProperties properties) {
        this.s3Client = s3Client;
        this.properties = properties;
    }

    public void put(String key, String contentType, byte[] bytes) {
        requireConfigured();
        try {
            ensureBucket();
            s3Client.putObject(b -> b.bucket(properties.getBucket()).key(key).contentType(contentType).build(),
                    RequestBody.fromBytes(bytes));
            byte[] stored = s3Client.getObjectAsBytes(b -> b.bucket(properties.getBucket()).key(key).build()).asByteArray();
            if (stored.length != bytes.length) {
                throw new ServiceException(OssErrorCodeEnum.OSS_WRITE_FAILED, key);
            }
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("Object storage write failed: key={}", key, e);
            throw new ServiceException(OssErrorCodeEnum.OSS_WRITE_FAILED, key);
        }
    }

    public void remove(String key) {
        try {
            requireConfigured();
            s3Client.deleteObject(b -> b.bucket(properties.getBucket()).key(key).build());
        } catch (Exception e) {
            log.warn("Object storage cleanup failed for key {}: {}", key, e.getMessage());
        }
    }

    public byte[] get(String key) {
        requireConfigured();
        try {
            return s3Client.getObjectAsBytes(b -> b.bucket(properties.getBucket()).key(key).build()).asByteArray();
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("Object storage read failed: key={}", key, e);
            throw new ServiceException(OssErrorCodeEnum.OSS_READ_FAILED, key);
        }
    }

    private void ensureBucket() {
        if (bucketEnsured.get()) {
            return;
        }
        synchronized (bucketEnsured) {
            if (bucketEnsured.get()) {
                return;
            }
            try {
                s3Client.headBucket(b -> b.bucket(properties.getBucket()).build());
            } catch (NoSuchBucketException e) {
                s3Client.createBucket(b -> b.bucket(properties.getBucket()).build());
            }
            bucketEnsured.set(true);
        }
    }

    private void requireConfigured() {
        if (StringUtils.isBlank(properties.getBucket())) {
            throw new ServiceException(OssErrorCodeEnum.OSS_NOT_CONFIGURED);
        }
    }
}
