package io.mockx.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "mockx.e2e")
public class E2eProperties {
    /** 是否播种测试账号；默认关闭，本地/e2e 环境经 MOCKX_E2E_ENABLED=true 显式开启。 */
    private boolean enabled;
    private String username;
    private String password;
}
