package io.mockx.service.config;

import io.mockx.service.entity.AdminAccountEntity;
import io.mockx.service.entity.enums.AdminRoleEnum;
import io.mockx.service.entity.enums.UserStatusEnum;
import io.mockx.service.repository.AdminAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import io.mockx.service.config.AdminProperties;

/**
 * 初始管理员种子（2026-12-17 两表分离）：upsert 到 administrators 表（SUPER），
 * 密码哈希来自环境变量（MOCKX_ADMIN_USERNAME / MOCKX_ADMIN_PASSWORD_HASH）。
 */
@Component
public class AdminInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminInitializer.class);

    private final AdminAccountRepository adminAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final AdminProperties adminProperties;

    public AdminInitializer(AdminAccountRepository adminAccountRepository, PasswordEncoder passwordEncoder,
                            AdminProperties adminProperties) {
        this.adminAccountRepository = adminAccountRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminProperties = adminProperties;
    }

    @Override
    public void run(ApplicationArguments args) {
        upsertAdminAccount();
    }

    private void upsertAdminAccount() {
        String username = adminProperties.getUsername();
        String passwordHash = adminProperties.getPasswordHash();
        if (username == null || username.isBlank()) {
            throw new IllegalStateException("MOCKX_ADMIN_USERNAME not configured: the initial admin username must be injected via environment variable, refusing to start");
        }
        AdminAccountEntity existing = adminAccountRepository.findByUsername(username);
        if (existing == null) {
            if (passwordHash == null || passwordHash.isBlank()) {
                throw new IllegalStateException("MOCKX_ADMIN_PASSWORD_HASH not configured: the initial admin password hash must be injected via environment variable, refusing to start");
            }
            requireBcryptHash(passwordHash);
            AdminAccountEntity admin = new AdminAccountEntity();
            admin.setUsername(username);
            admin.setPassword(passwordHash);
            admin.setName("Administrator");
            admin.setRole(AdminRoleEnum.SUPER);
            admin.setStatus(UserStatusEnum.ENABLED);
            adminAccountRepository.save(admin);
            log.info("Initial administrator account created: {}", username);
            return;
        }
        if (passwordHash != null && !passwordHash.isBlank() && !passwordHash.equals(existing.getPassword())) {
            requireBcryptHash(passwordHash);
            existing.setPassword(passwordHash);
            adminAccountRepository.save(existing);
            log.info("Initial administrator account updated: {}", username);
            return;
        }
        log.info("Initial administrator account unchanged, seeding skipped: {}", username);
    }

    private void requireBcryptHash(String passwordHash) {
        boolean bcrypt = passwordHash.startsWith("$2a$") || passwordHash.startsWith("$2b$") || passwordHash.startsWith("$2y$");
        if (!bcrypt) {
            throw new IllegalStateException("MOCKX_ADMIN_PASSWORD_HASH must be a BCrypt hash ($2a/$2b/$2y prefix), plain-text passwords are not accepted");
        }
    }
}
