package io.mockx.service.config;

import io.mockx.service.entity.AdminAccountEntity;
import io.mockx.service.entity.enums.AdminRoleEnum;
import io.mockx.service.entity.enums.UserStatusEnum;
import io.mockx.service.repository.AdminAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import io.mockx.service.config.AdminInitializer;
import io.mockx.service.config.AdminProperties;

class AdminInitializerTest {

    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuv";

    @Test
    void createsAdminAccountWhenMissing() {
        AdminAccountRepository repository = mock(AdminAccountRepository.class);
        when(repository.findByUsername("admin")).thenReturn(null);
        PasswordEncoder encoder = mock(PasswordEncoder.class);

        new AdminInitializer(repository, encoder, adminProperties()).run(null);

        verify(repository).save(any());
    }

    @Test
    void unchangedAdminAccountIsNotReseeded() {
        AdminAccountRepository repository = mock(AdminAccountRepository.class);
        when(repository.findByUsername("admin")).thenReturn(existingAdmin(HASH));
        PasswordEncoder encoder = mock(PasswordEncoder.class);

        new AdminInitializer(repository, encoder, adminProperties()).run(null);

        verify(repository, never()).save(any());
    }

    @Test
    void changedHashReseedsAdministratorAccount() {
        AdminAccountRepository repository = mock(AdminAccountRepository.class);
        when(repository.findByUsername("admin")).thenReturn(existingAdmin("$2a$10$oldepochash"));
        PasswordEncoder encoder = mock(PasswordEncoder.class);

        new AdminInitializer(repository, encoder, adminProperties()).run(null);

        verify(repository).save(any());
    }

    @Test
    void missingUsernameRefusesToStart() {
        AdminAccountRepository repository = mock(AdminAccountRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        AdminProperties properties = new AdminProperties();
        properties.setUsername(null);
        properties.setPasswordHash(HASH);

        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> new AdminInitializer(repository, encoder, properties).run(null))
                .isInstanceOf(IllegalStateException.class);
    }

    private AdminAccountEntity existingAdmin(String passwordHash) {
        AdminAccountEntity admin = new AdminAccountEntity();
        admin.setId(1L);
        admin.setUsername("admin");
        admin.setPassword(passwordHash);
        admin.setName("Administrator");
        admin.setRole(AdminRoleEnum.SUPER);
        admin.setStatus(UserStatusEnum.ENABLED);
        return admin;
    }

    private AdminProperties adminProperties() {
        AdminProperties properties = new AdminProperties();
        properties.setUsername("admin");
        properties.setPasswordHash(HASH);
        return properties;
    }
}
