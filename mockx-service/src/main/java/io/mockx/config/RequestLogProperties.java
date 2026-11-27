package io.mockx.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "mockx.request-log")
public class RequestLogProperties {

    /** 请求日志保留时长（小时）：超期日志由启动/定时清理删除；默认值定义在 application.yml。 */
    private int retentionHours;
}
