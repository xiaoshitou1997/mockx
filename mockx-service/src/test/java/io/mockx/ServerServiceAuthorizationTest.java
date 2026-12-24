package io.mockx;
import org.junit.jupiter.api.BeforeAll;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.SerializationFeature;
import io.mockx.common.util.JsonUtils;
import io.mockx.common.util.MatchUtils;

import io.mockx.common.error.CommonErrorCodeEnum;

import io.mockx.common.error.ErrorCode;

import io.mockx.service.entity.ServerEntity;
import io.mockx.common.error.ServiceException;
import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.repository.SceneRepository;
import io.mockx.service.repository.ServerRepository;
import io.mockx.service.repository.UserRepository;
import io.mockx.service.service.security.UserPrincipal;
import io.mockx.service.service.ServerManager;
import io.mockx.service.service.ServerService;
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

import static org.mockito.Mockito.when;
import static org.mockito.Mockito.lenient;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import io.mockx.service.exception.ServerErrorCodeEnum;
import io.mockx.service.service.WorkspaceService;

@ExtendWith(MockitoExtension.class)
class ServerServiceAuthorizationTest {
    @BeforeAll
    static void initMappers() {
        JsonMapper mapper = JsonMapper.builder()
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .build();
        JsonUtils.setMapperForTesting(mapper);
        MatchUtils.setMapperForTesting(mapper);
    }

    @Mock private ServerRepository serverRepository;
    @Mock private EndpointRepository endpointRepository;
    @Mock private SceneRepository sceneRepository;
    @Mock private UserRepository userRepository;
    @Mock private ServerManager serverManager;
    @Mock private io.mockx.service.service.WorkspaceService workspaceService;

    private ServerService service;
    private ServerEntity server;

    @BeforeEach
    void setUp() {
        service = new ServerService(serverRepository, endpointRepository, sceneRepository, userRepository, serverManager, workspaceService, null, null);
        server = new ServerEntity();
        server.setId(10L);
        server.setWorkspaceId(1L);
        lenient().when(serverRepository.findById(10L)).thenReturn(Optional.of(server));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void ownerCanReadServer() {
        authenticate(1L, "USER");
        assertThat(service.getOrThrow(10L)).isSameAs(server);
    }

    @Test
    void ownerCanWriteServer() {
        authenticate(1L, "USER");
        assertThat(service.getWritableOrThrow(10L)).isSameAs(server);
    }

    @Test
    void otherUserCannotReadServer() {
        authenticate(2L, "USER");
        org.mockito.Mockito.doThrow(new ServiceException(ServerErrorCodeEnum.SERVER_FORBIDDEN))
                .when(workspaceService).requireRead(org.mockito.ArgumentMatchers.any());
        assertError(ServerErrorCodeEnum.SERVER_FORBIDDEN, () -> service.getOrThrow(10L));
    }

    @Test
    void adminCanReadServer() {
        authenticate(99L, "SUPER");
        assertThat(service.getOrThrow(10L)).isSameAs(server);
    }

    @Test
    void adminCannotWriteOthersServer() {
        authenticate(99L, "SUPER");
        io.mockx.service.service.WorkspaceService workspaceService =
                org.mockito.Mockito.mock(io.mockx.service.service.WorkspaceService.class);
        org.mockito.Mockito.doThrow(new ServiceException(ServerErrorCodeEnum.SERVER_FORBIDDEN))
                .when(workspaceService).requireWrite(5L);
        ServerEntity wsServer = new ServerEntity();
        wsServer.setId(11L);
        wsServer.setWorkspaceId(5L);
        when(serverRepository.findById(11L)).thenReturn(Optional.of(wsServer));
        ServerService full = new ServerService(serverRepository, endpointRepository, sceneRepository,
                userRepository, serverManager, workspaceService, null, null);
        assertError(ServerErrorCodeEnum.SERVER_FORBIDDEN, () -> full.getWritableOrThrow(11L));
    }

    @Test
    void unauthenticatedRequestIsRejected() {
        // 鉴权检查在 WorkspaceService.requireRead（SecurityUtils.current）内：未认证 → COMMON_UNAUTHORIZED 透传
        org.mockito.Mockito.doThrow(new ServiceException(io.mockx.common.error.CommonErrorCodeEnum.COMMON_UNAUTHORIZED))
                .when(workspaceService).requireRead(org.mockito.ArgumentMatchers.any());
        assertError(CommonErrorCodeEnum.COMMON_UNAUTHORIZED, () -> service.getOrThrow(10L));
    }

    @Test
    void missingServerReturnsNotFound() {
        authenticate(1L, "USER");
        when(serverRepository.findById(11L)).thenReturn(Optional.empty());
        assertError(ServerErrorCodeEnum.SERVER_NOT_FOUND, () -> service.getOrThrow(11L));
    }

    private void authenticate(Long userId, String role) {
        UserPrincipal principal = new UserPrincipal(userId, "user-" + userId, role);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, Collections.emptyList()));
    }

    private void assertError(ErrorCode expected, Runnable action) {
        ServiceException exception = catchThrowableOfType(action::run, ServiceException.class);
        assertThat(exception).isNotNull();
        assertThat(exception.getErrorCode()).isEqualTo(expected);
    }
}
