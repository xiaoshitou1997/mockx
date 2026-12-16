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

import io.mockx.service.config.AdminProperties;

@Component
public class AdminInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminInitializer.class);
    private static final String ADMIN_ROLE = "ADMIN";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AdminProperties adminProperties;

    public AdminInitializer(UserRepository userRepository, PasswordEncoder passwordEncoder,
                            AdminProperties adminProperties) {
        this.userRepository = userRepository;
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
        UserEntity existing = userRepository.findByUsername(username);
        if (existing == null) {
            if (passwordHash == null || passwordHash.isBlank()) {
                throw new IllegalStateException("MOCKX_ADMIN_PASSWORD_HASH not configured: the initial admin password hash must be injected via environment variable, refusing to start");
            }
            requireBcryptHash(passwordHash);
            UserEntity admin = new UserEntity();
            admin.setUsername(username);
            admin.setPassword(passwordHash);
            admin.setName("Administrator");
            admin.setRole(ADMIN_ROLE);
            admin.setStatus(UserStatusEnum.ENABLED);
            userRepository.save(admin);
            log.info("Initial admin account created: {}", username);
            return;
        }
        if (passwordHash != null && !passwordHash.isBlank() && !passwordHash.equals(existing.getPassword())) {
            requireBcryptHash(passwordHash);
            existing.setPassword(passwordHash);
            userRepository.save(existing);
            log.info("Initial admin account updated: {}", username);
            return;
        }
        log.info("Initial admin account unchanged, seeding skipped: {}", username);
    }

    private void requireBcryptHash(String passwordHash) {
        boolean bcrypt = passwordHash.startsWith("$2a$") || passwordHash.startsWith("$2b$") || passwordHash.startsWith("$2y$");
        if (!bcrypt) {
            throw new IllegalStateException("MOCKX_ADMIN_PASSWORD_HASH must be a BCrypt hash ($2a/$2b/$2y prefix), plain-text passwords are not accepted");
        }
    }
}
