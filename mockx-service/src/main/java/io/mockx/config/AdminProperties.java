package io.mockx.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "mockx.admin")
public class AdminProperties {
    private String username;

    /** 初始管理员口令的 BCrypt 哈希（MOCKX_ADMIN_PASSWORD_HASH 经 yml 占位符显式声明，哈希值不进代码与迁移脚本）。 */
    private String passwordHash;
}
