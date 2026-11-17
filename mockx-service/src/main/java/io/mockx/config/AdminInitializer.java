package io.mockx.config;

import io.mockx.enums.UserRole;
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
 * 系统首次部署时自动创建默认管理员账号。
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
            UserEntity admin = new UserEntity();
            admin.setUsername(adminProperties.getUsername());
            admin.setPassword(passwordEncoder.encode(adminProperties.getPassword()));
            admin.setName("Administrator");
            admin.setRole("ADMIN");
            admin.setStatus(UserStatus.ENABLED);
            userRepository.save(admin);
            log.info("已创建默认管理员账号: {}", adminProperties.getUsername());
        }
        if (e2eProperties.isEnabled() && userRepository.findByUsername(e2eProperties.getUsername()) == null) {
            UserEntity e2e = new UserEntity();
            e2e.setUsername(e2eProperties.getUsername());
            e2e.setPassword(passwordEncoder.encode(e2eProperties.getPassword()));
            e2e.setName("E2E Test User");
            e2e.setRole("USER");
            e2e.setStatus(UserStatus.ENABLED);
            userRepository.save(e2e);
            log.info("已创建 E2E 测试账号: {}", e2eProperties.getUsername());
        }
    }
}
