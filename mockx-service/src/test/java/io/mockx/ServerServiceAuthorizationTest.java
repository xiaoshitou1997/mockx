package io.mockx;
import org.junit.jupiter.api.BeforeAll;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.mockx.util.JsonUtils;
import io.mockx.util.MatchUtils;

import io.mockx.common.error.CommonErrorCodeEnum;

import io.mockx.common.error.ErrorCode;

import io.mockx.entity.ServerEntity;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.repository.EndpointRepository;
import io.mockx.repository.SceneRepository;
import io.mockx.repository.ServerRepository;
import io.mockx.repository.UserRepository;
import io.mockx.security.UserPrincipal;
import io.mockx.service.ServerManager;
import io.mockx.service.ServerService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class ServerServiceAuthorizationTest {
    @BeforeAll
    static void initMappers() {
        ObjectMapper mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);
        JsonUtils.setMapperForTesting(mapper);
        MatchUtils.setMapperForTesting(mapper);
    }


    @Mock private ServerRepository serverRepository;
    @Mock private EndpointRepository endpointRepository;
    @Mock private SceneRepository sceneRepository;
    @Mock private UserRepository userRepository;
    @Mock private ServerManager serverManager;

    private ServerService service;
    private ServerEntity server;

    @BeforeEach
    void setUp() {
        service = new ServerService(serverRepository, endpointRepository, sceneRepository, userRepository, serverManager, null, null, null, null);
        server = new ServerEntity();
        server.setId(10L);
        server.setUserId(1L);
        lenient().when(serverRepository.findById(10L)).thenReturn(Optional.of(server));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void ownerCanReadServer() {
        authenticate(1L, "USER");
        assertSame(server, service.getOrThrow(10L));
    }

    @Test
    void ownerCanWriteServer() {
        authenticate(1L, "USER");
        assertSame(server, service.getWritableOrThrow(10L));
    }

    @Test
    void otherUserCannotReadServer() {
        authenticate(2L, "USER");
        assertError(MockxErrorCodeEnum.SERVER_FORBIDDEN, () -> service.getOrThrow(10L));
    }

    @Test
    void adminCanReadServer() {
        authenticate(99L, "ADMIN");
        assertSame(server, service.getOrThrow(10L));
    }

    @Test
    void adminCannotWriteOthersServer() {
        // 2026-09-20 ruling: admin is a purely administrative role — requireWrite always rejects admin
        authenticate(99L, "ADMIN");
        io.mockx.service.WorkspaceService workspaceService =
                org.mockito.Mockito.mock(io.mockx.service.WorkspaceService.class);
        org.mockito.Mockito.doThrow(new ServiceException(MockxErrorCodeEnum.SERVER_FORBIDDEN))
                .when(workspaceService).requireWrite(5L);
        ServerEntity wsServer = new ServerEntity();
        wsServer.setId(11L);
        wsServer.setUserId(1L);
        wsServer.setWorkspaceId(5L);
        when(serverRepository.findById(11L)).thenReturn(Optional.of(wsServer));
        ServerService full = new ServerService(serverRepository, endpointRepository, sceneRepository,
                userRepository, serverManager, workspaceService, null, null, null);
        assertError(MockxErrorCodeEnum.SERVER_FORBIDDEN, () -> full.getWritableOrThrow(11L));
    }

    @Test
    void unauthenticatedRequestIsRejected() {
        assertError(CommonErrorCodeEnum.COMMON_UNAUTHORIZED, () -> service.getOrThrow(10L));
    }

    @Test
    void missingServerReturnsNotFound() {
        authenticate(1L, "USER");
        when(serverRepository.findById(11L)).thenReturn(Optional.empty());
        assertError(MockxErrorCodeEnum.SERVER_NOT_FOUND, () -> service.getOrThrow(11L));
    }

    private void authenticate(Long userId, String role) {
        UserPrincipal principal = new UserPrincipal(userId, "user-" + userId, role);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, Collections.emptyList()));
    }

    private void assertError(ErrorCode expected, Runnable action) {
        ServiceException exception = assertThrows(ServiceException.class, action::run);
        assertEquals(expected, exception.getErrorCode());
    }
}
