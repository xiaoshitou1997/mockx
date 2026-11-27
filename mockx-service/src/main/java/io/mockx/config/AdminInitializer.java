package io.mockx.config;

import io.mockx.enums.UserStatus;
import io.mockx.entity.UserEntity;
import io.mockx.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 初始管理员（ApplicationRunner，Flyway 迁移完成后执行）：按 env 幂等 upsert 管理员账号；
 * env 注入 BCrypt 哈希（MOCKX_ADMIN_PASSWORD_HASH），改密 = 改 env 重启，不提供 UI 改密入口。
 * 账号缺失且 env 未配置时拒绝启动；日志记 created/skipped 不记凭据值。
 */
@Component
public class AdminInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminInitializer.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AdminProperties adminProperties;
    private final E2eProperties e2eProperties;

    public AdminInitializer(UserRepository userRepository, PasswordEncoder passwordEncoder,
                            AdminProperties adminProperties, E2eProperties e2eProperties) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminProperties = adminProperties;
        this.e2eProperties = e2eProperties;
    }

    @Override
    public void run(ApplicationArguments args) {
        long adminCount = userRepository.countByRole("ADMIN");
        if (adminCount == 0) {
            String passwordHash = adminProperties.getPasswordHash();
            if (passwordHash == null || passwordHash.isBlank()) {
                // fail-fast：无管理员且未注入口令哈希时，不允许以默认弱口令拉起系统
                throw new IllegalStateException("MOCKX_ADMIN_PASSWORD_HASH 未配置：初始管理员口令哈希必须经环境变量注入，拒绝启动");
            }
            requireBcryptHash(passwordHash);
            UserEntity admin = new UserEntity();
            admin.setUsername(adminProperties.getUsername());
            // 口令以 BCrypt 哈希形态注入，直接存储；登录时经编码器 matches 恒定时间比较
            admin.setPassword(passwordHash);
            admin.setName("Administrator");
            admin.setRole("ADMIN");
            admin.setStatus(UserStatus.ENABLED);
            userRepository.save(admin);
            log.info("已创建初始管理员账号: {}", adminProperties.getUsername());
        }
        if (e2eProperties.isEnabled()) {
            String e2ePassword = e2eProperties.getPassword();
            if (e2ePassword == null || e2ePassword.isBlank()) {
                // fail-fast：开启播种但未注入口令属配置错误
                throw new IllegalStateException("MOCKX_E2E_PASSWORD 未配置：启用 E2E 账号播种时必须经环境变量注入口令");
            }
            if (userRepository.findByUsername(e2eProperties.getUsername()) == null) {
                UserEntity e2e = new UserEntity();
                e2e.setUsername(e2eProperties.getUsername());
                // e2e 账号为测试夹具：env 注入明文口令，播种时编码存储
                e2e.setPassword(passwordEncoder.encode(e2ePassword));
                e2e.setName("E2E Test User");
                e2e.setRole("USER");
                e2e.setStatus(UserStatus.ENABLED);
                userRepository.save(e2e);
                log.info("已创建 E2E 测试账号: {}", e2eProperties.getUsername());
            }
        }
    }

    /** 哈希形态校验：必须是 BCrypt（$2a/$2b/$2y 前缀），防止误注入明文口令造成弱凭据。 */
    private void requireBcryptHash(String passwordHash) {
        boolean bcrypt = passwordHash.startsWith("$2a$") || passwordHash.startsWith("$2b$") || passwordHash.startsWith("$2y$");
        if (!bcrypt) {
            throw new IllegalStateException("MOCKX_ADMIN_PASSWORD_HASH 必须是 BCrypt 哈希（$2a/$2b/$2y 前缀），不接受明文口令");
        }
    }
}
