package io.mockx.config;

import io.mockx.entity.UserEntity;
import io.mockx.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminInitializerTest {

    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuv";

    @Test
    void disabledE2eAccountIsNotSeeded() {
        UserRepository repository = mock(UserRepository.class);
        when(repository.findByUsername("admin")).thenReturn(existingAdmin());
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        E2eProperties e2e = e2e(false);

        new AdminInitializer(repository, encoder, adminProperties(), e2e).run(null);

        verify(repository, never()).save(any());
    }

    @Test
    void enabledE2eAccountSeededOnlyWhenMissing() {
        UserRepository repository = mock(UserRepository.class);
        when(repository.findByUsername("admin")).thenReturn(existingAdmin());
        when(repository.findByUsername("e2e")).thenReturn(null);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        when(encoder.encode(anyString())).thenReturn("encoded");
        E2eProperties e2e = e2e(true);

        new AdminInitializer(repository, encoder, adminProperties(), e2e).run(null);

        verify(repository).save(any());
    }

    @Test
    void missingAdminHashRefusesToStart() {
        UserRepository repository = mock(UserRepository.class);
        when(repository.findByUsername(anyString())).thenReturn(null);
        AdminProperties adminProperties = new AdminProperties();
        adminProperties.setUsername("admin");

        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> new AdminInitializer(repository, mock(PasswordEncoder.class), adminProperties, e2e(false)).run(null));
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

    private static E2eProperties e2e(boolean enabled) {
        E2eProperties properties = new E2eProperties();
        properties.setEnabled(enabled);
        properties.setUsername("e2e");
        properties.setPassword("changeme123");
        return properties;
    }
}
