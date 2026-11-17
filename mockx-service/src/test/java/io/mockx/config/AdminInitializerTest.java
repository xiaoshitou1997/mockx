package io.mockx.config;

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

    @Test
    void disabledE2eAccountIsNotSeeded() {
        UserRepository repository = mock(UserRepository.class);
        when(repository.countByRole("ADMIN")).thenReturn(1L);
        E2eProperties e2e = e2e(false);

        new AdminInitializer(repository, mock(PasswordEncoder.class), new AdminProperties(), e2e).run(null);

        verify(repository, never()).findByUsername(anyString());
        verify(repository, never()).save(any());
    }

    @Test
    void enabledE2eAccountSeededOnlyWhenMissing() {
        UserRepository repository = mock(UserRepository.class);
        when(repository.countByRole("ADMIN")).thenReturn(1L);
        when(repository.findByUsername("e2e")).thenReturn(null);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        when(encoder.encode(anyString())).thenReturn("encoded");
        E2eProperties e2e = e2e(true);

        new AdminInitializer(repository, encoder, new AdminProperties(), e2e).run(null);

        verify(repository).save(any());
    }

    private static E2eProperties e2e(boolean enabled) {
        E2eProperties properties = new E2eProperties();
        properties.setEnabled(enabled);
        properties.setUsername("e2e");
        properties.setPassword("changeme123");
        return properties;
    }
}
