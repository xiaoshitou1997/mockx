package io.mockx.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "mockx.e2e")
public class E2eProperties {
    /** 是否播种测试账号；生产/公网部署应关闭（MOCKX_E2E_ENABLED=false）。 */
    private boolean enabled = true;
    private String username;
    private String password;
}
