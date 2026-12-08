package io.mockx.service.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;


/**
 * 对象存储应用侧配置：仅桶名（应用业务配置）。
 * endpoint/凭据/区域由 spring-cloud-aws starter 官方属性 spring.cloud.aws.* 承载，不自建载体、不复制官方字段。
 */
@Data
@Component
@ConfigurationProperties(prefix = "mockx.oss")
public class OssProperties {
    private String bucket;
}
