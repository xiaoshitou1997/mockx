package io.mockx.service.config;

import io.mockx.service.entity.UserEntity;
import io.mockx.service.entity.enums.UserStatusEnum;
import io.mockx.service.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** R1' 合表改向：引导管理员在 users 表幂等 upsert（role=SUPER / status=ENABLED 收敛）。 */
class AdminInitializerTest {

    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuv";

    /** AdminInitializer 从环境变量取凭据（缺省 admin），测试跟随同一取值口径。 */
    private static String adminUsername() {
        return System.getenv().getOrDefault("MOCKX_ADMIN_USERNAME", "admin");
    }

    @Test
    void createsAdminUserWhenMissing() {
        UserRepository repository = mock(UserRepository.class);
        when(repository.findByUsername(adminUsername())).thenReturn(null);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        when(encoder.encode(anyString())).thenReturn(HASH);

        new AdminInitializer(repository, encoder).run(null);

        ArgumentCaptor<UserEntity> saved = ArgumentCaptor.forClass(UserEntity.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getUsername()).isEqualTo(adminUsername());
        assertThat(saved.getValue().getPassword()).isEqualTo(HASH);
        assertThat(saved.getValue().getRole()).isEqualTo("SUPER");
        assertThat(saved.getValue().getStatus()).isEqualTo(UserStatusEnum.ENABLED);
    }

    @Test
    void existingNonSuperUserIsReconciledToSuper() {
        UserRepository repository = mock(UserRepository.class);
        when(repository.findByUsername(adminUsername())).thenReturn(existing("USER", UserStatusEnum.ENABLED));
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        when(encoder.encode(anyString())).thenReturn(HASH);

        new AdminInitializer(repository, encoder).run(null);

        ArgumentCaptor<UserEntity> saved = ArgumentCaptor.forClass(UserEntity.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getRole()).isEqualTo("SUPER");
        assertThat(saved.getValue().getStatus()).isEqualTo(UserStatusEnum.ENABLED);
    }

    @Test
    void alreadySuperEnabledUserIsNotReseeded() {
        UserRepository repository = mock(UserRepository.class);
        when(repository.findByUsername(adminUsername())).thenReturn(existing("SUPER", UserStatusEnum.ENABLED));
        PasswordEncoder encoder = mock(PasswordEncoder.class);

        new AdminInitializer(repository, encoder).run(null);

        verify(repository, never()).save(any());
    }

    @Test
    void disabledSuperUserIsRestoredToEnabled() {
        UserRepository repository = mock(UserRepository.class);
        when(repository.findByUsername(adminUsername())).thenReturn(existing("SUPER", UserStatusEnum.DISABLED));
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        when(encoder.encode(anyString())).thenReturn(HASH);

        new AdminInitializer(repository, encoder).run(null);

        ArgumentCaptor<UserEntity> saved = ArgumentCaptor.forClass(UserEntity.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getRole()).isEqualTo("SUPER");
        assertThat(saved.getValue().getStatus()).isEqualTo(UserStatusEnum.ENABLED);
    }

    private UserEntity existing(String role, UserStatusEnum status) {
        UserEntity user = new UserEntity();
        user.setId(1L);
        user.setUsername(adminUsername());
        user.setPassword(HASH);
        user.setName("Platform Admin");
        user.setRole(role);
        user.setStatus(status);
        return user;
    }
}
