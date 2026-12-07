package io.mockx.service.integration.oss;

import io.mockx.service.config.OssProperties;
import io.mockx.common.error.ServiceException;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import io.mockx.service.exception.OssErrorCodeEnum;

import io.mockx.service.service.S3SigV4Signer;

@Service
public class S3CompatibleClient {

    private static final Logger log = LoggerFactory.getLogger(S3CompatibleClient.class);

    private static final long CONNECT_TIMEOUT_MILLIS = 5_000L;
    private static final long READ_TIMEOUT_MILLIS = 30_000L;

    private final OssProperties properties;
    private final RestClient restClient;
    private final S3SigV4Signer signer;
    private final AtomicBoolean bucketEnsured = new AtomicBoolean(false);

    @org.springframework.beans.factory.annotation.Autowired
    public S3CompatibleClient(OssProperties properties) {
        this(buildRestClient(), properties);
    }

    S3CompatibleClient(RestClient restClient, OssProperties properties) {
        this.properties = properties;
        this.restClient = restClient;
        this.signer = StringUtils.isAnyBlank(properties.getAccessKey(), properties.getSecretKey())
                ? null
                : new S3SigV4Signer(properties.getRegion(), properties.getAccessKey(), properties.getSecretKey());
    }

    private static RestClient buildRestClient() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(CONNECT_TIMEOUT_MILLIS));
        factory.setReadTimeout(Duration.ofMillis(READ_TIMEOUT_MILLIS));
        return RestClient.builder().requestFactory(factory).build();
    }

    public void put(String key, String contentType, byte[] bytes) {
        requireConfigured();
        try {
            ensureBucket();
            exchange(HttpMethod.PUT, objectUri(key), bytes, contentType);
            byte[] stored = exchange(HttpMethod.GET, objectUri(key), null, null);
            if (stored == null || stored.length != bytes.length) {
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
            exchange(HttpMethod.DELETE, objectUri(key), null, null);
        } catch (Exception e) {
            log.warn("S3 cleanup failed for object {}: {}", key, e.getMessage());
        }
    }

    public byte[] get(String key) {
        requireConfigured();
        try {
            return exchange(HttpMethod.GET, objectUri(key), null, null);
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
            URI bucketUri = bucketUri();
            try {
                exchange(HttpMethod.HEAD, bucketUri, null, null);
            } catch (RestClientResponseException e) {
                if (e.getStatusCode().value() == 404) {
                    exchange(HttpMethod.PUT, bucketUri, null, null);
                } else {
                    throw e;
                }
            }
            bucketEnsured.set(true);
        }
    }

    private byte[] exchange(HttpMethod method, URI uri, byte[] payload, String contentType) {
        Map<String, String> headers = signer.signedHeaders(method.name(), uri, payload, contentType, Instant.now());
        RestClient.RequestBodySpec request = restClient.method(method).uri(uri);
        for (Map.Entry<String, String> header : headers.entrySet()) {
            if (!"host".equalsIgnoreCase(header.getKey())) {
                request.header(header.getKey(), header.getValue());
            }
        }
        if (payload != null) {
            request.contentType(StringUtils.isBlank(contentType)
                    ? MediaType.APPLICATION_OCTET_STREAM : MediaType.parseMediaType(contentType));
            request.body(payload);
        }
        return request.retrieve().body(byte[].class);
    }

    private URI objectUri(String key) {
        return URI.create(endpointBase() + "/" + properties.getBucket() + "/" + encodeKey(key));
    }

    private URI bucketUri() {
        return URI.create(endpointBase() + "/" + properties.getBucket());
    }

    private String endpointBase() {
        return properties.getEndpoint().replaceAll("/+$", "");
    }

    private static String encodeKey(String key) {
        StringBuilder encoded = new StringBuilder();
        for (String segment : key.split("/", -1)) {
            if (encoded.length() > 0) {
                encoded.append('/');
            }
            encoded.append(java.net.URLEncoder.encode(segment, java.nio.charset.StandardCharsets.UTF_8)
                    .replace("+", "%20"));
        }
        return encoded.toString();
    }

    private void requireConfigured() {
        if (signer == null || StringUtils.isAnyBlank(properties.getBucket(), properties.getEndpoint())) {
            throw new ServiceException(OssErrorCodeEnum.OSS_NOT_CONFIGURED);
        }
    }
}