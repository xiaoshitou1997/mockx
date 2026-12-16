package io.mockx.service.service.security;

import io.mockx.service.entity.enums.UserStatusEnum;
import io.mockx.service.config.JwtProperties;
import io.mockx.service.entity.UserEntity;
import io.mockx.service.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.util.Optional;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.service.security.JwtAuthenticationFilter;
import io.mockx.service.service.security.JwtService;
import io.mockx.service.service.security.PermissionResolver;
import io.mockx.service.service.security.TokenBlacklistService;
import io.mockx.service.service.security.UserPrincipal;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    @Mock UserRepository userRepository;
    @Mock FilterChain chain;
    @Mock HttpServletRequest request;
    @Mock HttpServletResponse response;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void noAuthHeaderLeavesContextEmpty() throws Exception {
        when(request.getHeader("Authorization")).thenReturn(null);
        newFilter().doFilter(request, response, chain);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(chain).doFilter(request, response);
    }

    @Test
    void nonBearerHeaderLeavesContextEmpty() throws Exception {
        when(request.getHeader("Authorization")).thenReturn("Basic abc");
        newFilter().doFilter(request, response, chain);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void invalidTokenClearsContext() throws Exception {
        when(request.getHeader("Authorization")).thenReturn("Bearer not-a-jwt");
        newFilter().doFilter(request, response, chain);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void disabledUserClearsContext() throws Exception {
        when(request.getHeader("Authorization")).thenReturn("Bearer " + token());
        UserEntity user = new UserEntity();
        user.setStatus(UserStatusEnum.DISABLED);
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));
        newFilter().doFilter(request, response, chain);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void missingUserClearsContext() throws Exception {
        when(request.getHeader("Authorization")).thenReturn("Bearer " + token());
        when(userRepository.findById(7L)).thenReturn(Optional.empty());
        newFilter().doFilter(request, response, chain);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void validUserSetsAuthentication() throws Exception {
        when(request.getHeader("Authorization")).thenReturn("Bearer " + token());
        UserEntity user = new UserEntity();
        user.setStatus(UserStatusEnum.ENABLED);
        user.setUsername("bob");
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));

        newFilter().doFilter(request, response, chain);

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth).isNotNull();
        UserPrincipal principal = (UserPrincipal) auth.getPrincipal();
        assertThat(principal).isNotNull();
        assertThat(auth.getAuthorities()).isNotNull();
    }

    private JwtAuthenticationFilter newFilter() {
        return new JwtAuthenticationFilter(service(), userRepository, org.mockito.Mockito.mock(io.mockx.service.service.security.PermissionResolver.class),
                new io.mockx.service.service.security.TokenBlacklistService(
                        org.mockito.Mockito.mock(org.springframework.beans.factory.ObjectProvider.class)));
    }

    private JwtService service() {
        JwtProperties props = new JwtProperties();
        props.setSecret("mockx-test-key-0123456789abcdefghijklmnopqrstuvwxyz");
        props.setExpireMinutes(60);
        return new JwtService(props);
    }

    private String token() {
        return service().generate(7L, "bob", "ADMIN");
    }
}
