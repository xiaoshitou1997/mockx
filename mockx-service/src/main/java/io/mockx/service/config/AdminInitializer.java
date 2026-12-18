package io.mockx.service.config;

import io.mockx.service.entity.UserEntity;
import io.mockx.service.entity.enums.UserStatusEnum;
import io.mockx.service.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 引导管理员（R1' 合表改向）：users 表 role=SUPER 幂等 upsert。
 * 管理员=特权用户（sub2api/GitLab 形态）；凭据来源环境变量，缺省与测试种子一致。
 */
@Component
public class AdminInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminInitializer.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String username;
    private final String password;

    public AdminInitializer(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        // 缺省口径：环境变量缺失或为空白串一律回退默认（compose 的 ${VAR:-} 会注入空串而非缺席）
        this.username = envOr("MOCKX_ADMIN_USERNAME", "admin");
        this.password = envOr("MOCKX_ADMIN_PASSWORD", "system-admin-password");
    }

    private static String envOr(String key, String fallback) {
        String value = System.getenv(key);
        return value == null || value.isBlank() ? fallback : value;
    }

    @Override
    public void run(ApplicationArguments args) {
        upsertAdminUser();
    }

    private void upsertAdminUser() {
        UserEntity existing = userRepository.findByUsername(username);
        if (existing == null) {
            UserEntity admin = new UserEntity();
            admin.setUsername(username);
            admin.setPassword(passwordEncoder.encode(password));
            admin.setName("Platform Admin");
            admin.setRole("SUPER");
            admin.setStatus(UserStatusEnum.ENABLED);
            userRepository.save(admin);
            log.info("Bootstrap admin '{}' created with role SUPER", username);
            return;
        }
        boolean changed = false;
        if (!"SUPER".equals(existing.getRole())) {
            existing.setRole("SUPER");
            changed = true;
        }
        if (existing.getStatus() != UserStatusEnum.ENABLED) {
            existing.setStatus(UserStatusEnum.ENABLED);
            changed = true;
        }
        if (changed) {
            userRepository.save(existing);
            log.info("Bootstrap admin '{}' reconciled to role SUPER / ENABLED", username);
        }
    }
}
