package io.mockx.security;

import io.mockx.enums.UserStatus;
import io.mockx.config.JwtProperties;
import io.mockx.entity.UserEntity;
import io.mockx.repository.UserRepository;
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

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(chain).doFilter(request, response);
    }

    @Test
    void nonBearerHeaderLeavesContextEmpty() throws Exception {
        when(request.getHeader("Authorization")).thenReturn("Basic abc");
        newFilter().doFilter(request, response, chain);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void invalidTokenClearsContext() throws Exception {
        when(request.getHeader("Authorization")).thenReturn("Bearer not-a-jwt");
        newFilter().doFilter(request, response, chain);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void disabledUserClearsContext() throws Exception {
        when(request.getHeader("Authorization")).thenReturn("Bearer " + token());
        UserEntity user = new UserEntity();
        user.setStatus(UserStatus.DISABLED);
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));
        newFilter().doFilter(request, response, chain);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void missingUserClearsContext() throws Exception {
        when(request.getHeader("Authorization")).thenReturn("Bearer " + token());
        when(userRepository.findById(7L)).thenReturn(Optional.empty());
        newFilter().doFilter(request, response, chain);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void validUserSetsAuthentication() throws Exception {
        when(request.getHeader("Authorization")).thenReturn("Bearer " + token());
        UserEntity user = new UserEntity();
        user.setStatus(UserStatus.ENABLED);
        user.setUsername("bob");
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));

        newFilter().doFilter(request, response, chain);

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(auth);
        UserPrincipal principal = (UserPrincipal) auth.getPrincipal();
        assertNotNull(principal);
        assertNotNull(auth.getAuthorities());
    }

    private JwtAuthenticationFilter newFilter() {
        return new JwtAuthenticationFilter(service(), userRepository, org.mockito.Mockito.mock(io.mockx.security.PermissionResolver.class),
                new io.mockx.security.TokenBlacklistService());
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