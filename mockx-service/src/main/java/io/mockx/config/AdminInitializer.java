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
 * Initial admin account (ApplicationRunner, executed after Flyway migrations complete): idempotently upserts the admin
 * account based on env; the BCrypt hash is injected via env (MOCKX_ADMIN_PASSWORD_HASH); changing the password = change
 * env and restart; no UI password-change entry point is provided.
 * Startup is refused when the account is missing and env is not configured; logs record created/skipped but never credential values.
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
                // fail-fast: when no admin exists and no password hash is injected, do not allow booting with a default weak password
                throw new IllegalStateException("MOCKX_ADMIN_PASSWORD_HASH not configured: the initial admin password hash must be injected via environment variable, refusing to start");
            }
            requireBcryptHash(passwordHash);
            UserEntity admin = new UserEntity();
            admin.setUsername(adminProperties.getUsername());
            // The password is injected as a BCrypt hash and stored as-is; login compares via the encoder's constant-time matches()
            admin.setPassword(passwordHash);
            admin.setName("Administrator");
            admin.setRole("ADMIN");
            admin.setStatus(UserStatus.ENABLED);
            userRepository.save(admin);
            log.info("Initial admin account created: {}", adminProperties.getUsername());
        }
        if (e2eProperties.isEnabled()) {
            String e2ePassword = e2eProperties.getPassword();
            if (e2ePassword == null || e2ePassword.isBlank()) {
                // fail-fast: enabling seeding without injecting a password is a configuration error
                throw new IllegalStateException("MOCKX_E2E_PASSWORD not configured: the E2E account password must be injected via environment variable when E2E seeding is enabled");
            }
            if (userRepository.findByUsername(e2eProperties.getUsername()) == null) {
                UserEntity e2e = new UserEntity();
                e2e.setUsername(e2eProperties.getUsername());
                // The e2e account is a test fixture: plain-text password injected via env, encoded at seeding time
                e2e.setPassword(passwordEncoder.encode(e2ePassword));
                e2e.setName("E2E Test User");
                e2e.setRole("USER");
                e2e.setStatus(UserStatus.ENABLED);
                userRepository.save(e2e);
                log.info("E2E test account created: {}", e2eProperties.getUsername());
            }
        }
    }

    /** Hash format validation: must be BCrypt ($2a/$2b/$2y prefix), preventing accidental plain-text injection that would create weak credentials. */
    private void requireBcryptHash(String passwordHash) {
        boolean bcrypt = passwordHash.startsWith("$2a$") || passwordHash.startsWith("$2b$") || passwordHash.startsWith("$2y$");
        if (!bcrypt) {
            throw new IllegalStateException("MOCKX_ADMIN_PASSWORD_HASH must be a BCrypt hash ($2a/$2b/$2y prefix), plain-text passwords are not accepted");
        }
    }
}
