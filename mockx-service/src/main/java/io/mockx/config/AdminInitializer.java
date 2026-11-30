package io.mockx.config;

import io.mockx.entity.UserEntity;
import io.mockx.enums.UserStatus;
import io.mockx.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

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
        upsertAdminAccount();
        upsertE2eAccount();
    }

    private void upsertAdminAccount() {
        String username = adminProperties.getUsername();
        String passwordHash = adminProperties.getPasswordHash();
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
            admin.setRole("ADMIN");
            admin.setStatus(UserStatus.ENABLED);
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

    private void upsertE2eAccount() {
        if (!e2eProperties.isEnabled()) {
            return;
        }
        String username = e2eProperties.getUsername();
        String e2ePassword = e2eProperties.getPassword();
        if (e2ePassword == null || e2ePassword.isBlank()) {
            throw new IllegalStateException("MOCKX_E2E_PASSWORD not configured: the E2E account password must be injected via environment variable when E2E seeding is enabled");
        }
        UserEntity existing = userRepository.findByUsername(username);
        if (existing != null) {
            log.info("E2E test account unchanged, seeding skipped: {}", username);
            return;
        }
        UserEntity e2e = new UserEntity();
        e2e.setUsername(username);
        e2e.setPassword(passwordEncoder.encode(e2ePassword));
        e2e.setName("E2E Test User");
        e2e.setRole("USER");
        e2e.setStatus(UserStatus.ENABLED);
        userRepository.save(e2e);
        log.info("E2E test account created: {}", username);
    }

    private void requireBcryptHash(String passwordHash) {
        boolean bcrypt = passwordHash.startsWith("$2a$") || passwordHash.startsWith("$2b$") || passwordHash.startsWith("$2y$");
        if (!bcrypt) {
            throw new IllegalStateException("MOCKX_ADMIN_PASSWORD_HASH must be a BCrypt hash ($2a/$2b/$2y prefix), plain-text passwords are not accepted");
        }
    }
}
