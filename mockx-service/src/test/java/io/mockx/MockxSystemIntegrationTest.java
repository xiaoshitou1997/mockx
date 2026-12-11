package io.mockx;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import io.mockx.common.web.Result;
import io.mockx.service.entity.PermissionEntity;
import io.mockx.service.entity.RoleEntity;
import io.mockx.service.request.role.UpdateRolePermissionsReq;
import io.mockx.service.enums.PermissionNodeTypeEnum;
import io.mockx.service.repository.PermissionRepository;
import io.mockx.service.repository.RoleRepository;
import io.mockx.service.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.service.exception.ServerErrorCodeEnum;
import io.mockx.service.exception.WorkspaceErrorCodeEnum;

@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class MockxSystemIntegrationTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void registerPostgresDataProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    private static final String API_AUTH_ME = "/api/auth/me";
    private static final String API_AUTH_LOGIN = "/api/auth/login";
    private static final String API_SERVERS = "/api/servers";
    private static final String API_ROLES = "/api/roles";
    private static final String API_USERS = "/api/users";
    private static final String API_WORKSPACES = "/api/workspaces";
    private static final String AUTHORIZATION = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";
    private static final String WORKSPACE_HEADER = "X-Workspace-Id";

    private static final String SERVER_CREATE = "server:list:create";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper objectMapper;

    @Autowired
    private PermissionRepository permissionRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserService userService;

    @BeforeEach
    void seedPermissionTree() {
        role("USER", "server:list", "server:list:create", "workspace:page", "workspace:page:create");
        role("ADMIN", "role:list", "role:list:update", "user:list");
    }

    private RoleEntity role(String name, String... codes) {
        RoleEntity role = roleRepository.findByName(name)
                .orElseGet(() -> roleRepository.save(RoleEntity.of(name, "built-in role", true)));
        Set<PermissionEntity> permissions = new HashSet<>();
        for (String code : codes) {
            permissions.add(permissionRepository.findByCodeIn(List.of(code)).stream().findFirst()
                    .orElseGet(() -> permissionRepository.save(permission(code))));
        }
        role.setPermissions(permissions);
        return roleRepository.save(role);
    }

    private PermissionEntity permission(String code) {
        PermissionEntity permission = new PermissionEntity();
        permission.setCode(code);
        permission.setNodeType(switch (code.split(":").length) {
            case 1 -> PermissionNodeTypeEnum.DIRECTORY;
            case 2 -> PermissionNodeTypeEnum.PAGE;
            default -> PermissionNodeTypeEnum.ACTION;
        });
        permission.setSortOrder(1);
        return permission;
    }

    @Test
    void rejectsUnauthenticatedRequests() throws Exception {
        mockMvc.perform(get(API_AUTH_ME))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(CommonErrorCodeEnum.COMMON_UNAUTHORIZED.getCode()));
    }

    @Test
    void rejectsRemovedLocalRegisterChannelAndFailsLoginWithUnifiedCode() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"ab\",\"password\":\"short\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(CommonErrorCodeEnum.COMMON_UNAUTHORIZED.getCode()));

        mockMvc.perform(post(API_AUTH_LOGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"missing\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(CommonErrorCodeEnum.COMMON_LOGIN_FAILED.getCode()));
    }

    @Test
    void resolvesThreeTablePermissionsAndEnforcesAdminEndpoint() throws Exception {
        String username = uniqueUsername();
        String password = "system-test-password";
        String token = registerAndGetToken(username, password);

        mockMvc.perform(get(API_AUTH_ME).header(AUTHORIZATION, BEARER_PREFIX + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(CommonErrorCodeEnum.COMMON_SUCCESS.getCode()))
                .andExpect(jsonPath("$.data.permissionCodes").isArray())
                .andExpect(jsonPath("$.data.permissionCodes").value(org.hamcrest.Matchers.hasItem(SERVER_CREATE)));

        mockMvc.perform(get(API_USERS).header(AUTHORIZATION, BEARER_PREFIX + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(CommonErrorCodeEnum.COMMON_FORBIDDEN.getCode()));

        RoleEntity userRole = roleRepository.findByName("USER").orElseThrow(AssertionError::new);
        assertThat(userRole.getPermissions().stream() .map(PermissionEntity::getCode) .anyMatch(SERVER_CREATE::equals)).isTrue();
    }

    @Test
    void createsServerThenRejectsInvalidWorkspaceAndDuplicatePort() throws Exception {
        String token = registerAndGetToken(uniqueUsername(), "system-test-password");
        long workspaceId = createWorkspace(token);
        int port = 40000 + (int) (System.nanoTime() % 10000);
        String validServer = serverRequest("system-server-one", port);

        mockMvc.perform(post(API_SERVERS)
                        .header(AUTHORIZATION, BEARER_PREFIX + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validServer))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(WorkspaceErrorCodeEnum.WORKSPACE_REQUIRED.getCode()));

        mockMvc.perform(post(API_SERVERS)
                        .header(AUTHORIZATION, BEARER_PREFIX + token)
                        .header(WORKSPACE_HEADER, workspaceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(serverRequest("system-server-invalid-port", 0)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getCode()));

        mockMvc.perform(post(API_SERVERS)
                        .header(AUTHORIZATION, BEARER_PREFIX + token)
                        .header(WORKSPACE_HEADER, workspaceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validServer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").isNumber());

        mockMvc.perform(post(API_SERVERS)
                        .header(AUTHORIZATION, BEARER_PREFIX + token)
                        .header(WORKSPACE_HEADER, workspaceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(serverRequest("system-server-two", port)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(ServerErrorCodeEnum.PORT_IN_USE.getCode()));
    }

    @Test
    void rolePermissionChangesAreEnforcedForNewAuthenticatedRequests() throws Exception {
        String userToken = registerAndGetToken(uniqueUsername(), "system-test-password");
        long workspaceId = createWorkspace(userToken);
        RoleEntity userRole = roleRepository.findByName("USER").orElseThrow(AssertionError::new);
        List<String> originalPermissions = userRole.getPermissions().stream()
                .map(PermissionEntity::getCode)
                .collect(Collectors.toList());
        UpdateRolePermissionsReq reducedRequest = new UpdateRolePermissionsReq();
        reducedRequest.setPermissionCodes(originalPermissions.stream()
                .filter(permission -> !SERVER_CREATE.equals(permission))
                .collect(Collectors.toList()));
        UpdateRolePermissionsReq restoreRequest = new UpdateRolePermissionsReq();
        restoreRequest.setPermissionCodes(originalPermissions);
        String adminToken = loginAndGetToken("system-admin", "system-admin-password");

        try {
            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                            API_ROLES + "/" + userRole.getId() + "/permissions")
                            .header(AUTHORIZATION, BEARER_PREFIX + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(reducedRequest)))
                    .andExpect(status().isOk());

            mockMvc.perform(post(API_SERVERS)
                            .header(AUTHORIZATION, BEARER_PREFIX + userToken)
                            .header(WORKSPACE_HEADER, workspaceId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(serverRequest("permission-denied-server", 48080)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(CommonErrorCodeEnum.COMMON_FORBIDDEN.getCode()));
        } finally {
            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                            API_ROLES + "/" + userRole.getId() + "/permissions")
                            .header(AUTHORIZATION, BEARER_PREFIX + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(restoreRequest)))
                    .andExpect(status().isOk());
        }
    }

    private String registerAndGetToken(String username, String password) throws Exception {
        userService.register(username, password, username);
        return loginAndGetToken(username, password);
    }

    private String loginAndGetToken(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post(API_AUTH_LOGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return response(result).path("data").path("token").asText();
    }

    private long createWorkspace(String token) throws Exception {
        MvcResult result = mockMvc.perform(post(API_WORKSPACES)
                        .header(AUTHORIZATION, BEARER_PREFIX + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"system-workspace-" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return response(result).path("data").path("id").asLong();
    }

    private JsonNode response(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private String serverRequest(String name, int port) {
        return "{\"name\":\"" + name + "\",\"protocol\":\"HTTP\",\"port\":" + port + "}";
    }

    private String uniqueUsername() {
        return "system_" + UUID.randomUUID().toString().replace("-", "");
    }
}
