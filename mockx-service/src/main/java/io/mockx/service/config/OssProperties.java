package io.mockx.service.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;


@Data
@Component
@ConfigurationProperties(prefix = "mockx.oss")
public class OssProperties {
    private String bucket;
    private String endpoint;
    private String accessKey;
    private String secretKey;
    private String region;
}
