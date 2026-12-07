package io.mockx.service.config;

import io.mockx.service.entity.UserEntity;
import io.mockx.service.repository.UserRepository;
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
        UserRepository repository = mock(UserRepository.class);
        when(repository.findByUsername("admin")).thenReturn(null);
        PasswordEncoder encoder = mock(PasswordEncoder.class);

        new AdminInitializer(repository, encoder, adminProperties()).run(null);

        verify(repository).save(any());
    }

    @Test
    void unchangedAdminAccountIsNotReseeded() {
        UserRepository repository = mock(UserRepository.class);
        when(repository.findByUsername("admin")).thenReturn(existingAdmin());
        PasswordEncoder encoder = mock(PasswordEncoder.class);

        new AdminInitializer(repository, encoder, adminProperties()).run(null);

        verify(repository, never()).save(any());
    }

    @Test
    void missingAdminHashRefusesToStart() {
        UserRepository repository = mock(UserRepository.class);
        when(repository.findByUsername(anyString())).thenReturn(null);
        AdminProperties adminProperties = new AdminProperties();
        adminProperties.setUsername("admin");

        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> new AdminInitializer(repository, mock(PasswordEncoder.class), adminProperties).run(null));
    }

    private static UserEntity existingAdmin() {
        UserEntity admin = new UserEntity();
        admin.setUsername("admin");
        admin.setPassword(HASH);
        return admin;
    }

    private static AdminProperties adminProperties() {
        AdminProperties properties = new AdminProperties();
        properties.setUsername("admin");
        properties.setPasswordHash(HASH);
        return properties;
    }
}
