package io.mockx.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "mockx.app")
public class AppProperties {
    /** 前端应用基址（OIDC 回调重定向用），生产 https://mockx.cn */
    private String baseUrl = "https://mockx.cn";
}
