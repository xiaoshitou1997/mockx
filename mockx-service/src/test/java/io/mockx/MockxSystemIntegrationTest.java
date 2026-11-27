package io.mockx;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.mockx.common.web.ApiResponse;
import io.mockx.entity.PermissionEntity;
import io.mockx.entity.RoleEntity;
import io.mockx.dto.role.UpdateRolePermissionsRequest;
import io.mockx.enums.Permission;
import io.mockx.repository.PermissionRepository;
import io.mockx.repository.RoleRepository;
import io.mockx.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class MockxSystemIntegrationTest {

    private static final String API_AUTH_ME = "/api/auth/me";
    private static final String API_AUTH_LOGIN = "/api/auth/login";
    private static final String API_SERVERS = "/api/servers";
    private static final String API_ROLES = "/api/roles";
    private static final String API_USERS = "/api/users";
    private static final String API_WORKSPACES = "/api/workspaces";
    private static final String AUTHORIZATION = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";
    private static final String WORKSPACE_HEADER = "X-Workspace-Id";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PermissionRepository permissionRepository;

    @Autowired
    private RoleRepository roleRepository;

    /** 建号走管理员路径 UserService.register（自注册端点已移除）；登录走 /api/auth/login 取会话。 */
    @Autowired
    private UserService userService;

    @Test
    void rejectsUnauthenticatedRequests() throws Exception {
        mockMvc.perform(get(API_AUTH_ME))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));
    }

    @Test
    void rejectsRemovedLocalRegisterChannelAndFailsLoginWithUnifiedCode() throws Exception {
        // 本地自注册通道已移除（OIDC 联邦登录为唯一用户认证通道）：匿名建号请求按未认证拒绝
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"ab\",\"password\":\"short\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_UNAUTHORIZED"));

        // 登录失败统一 COMMON_LOGIN_FAILED，不区分「用户不存在」与「密码错误」（防账号枚举）
        mockMvc.perform(post(API_AUTH_LOGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"missing\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMON_LOGIN_FAILED"));
    }

    @Test
    void resolvesThreeTablePermissionsAndEnforcesAdminEndpoint() throws Exception {
        String username = uniqueUsername();
        String password = "system-test-password";
        String token = registerAndGetToken(username, password);

        mockMvc.perform(get(API_AUTH_ME).header(AUTHORIZATION, BEARER_PREFIX + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ApiResponse.SUCCESS_CODE))
                .andExpect(jsonPath("$.data.permissions").isArray())
                .andExpect(jsonPath("$.data.permissions").value(org.hamcrest.Matchers.hasItem(Permission.SERVER_CREATE.name())));

        mockMvc.perform(get(API_USERS).header(AUTHORIZATION, BEARER_PREFIX + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("COMMON_FORBIDDEN"));

        RoleEntity userRole = roleRepository.findByName("USER").orElseThrow(AssertionError::new);
        assertTrue(userRole.getPermissions().stream()
                .map(PermissionEntity::getCode)
                .anyMatch(Permission.SERVER_CREATE::equals));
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
                .andExpect(jsonPath("$.code").value("WORKSPACE_REQUIRED"));

        mockMvc.perform(post(API_SERVERS)
                        .header(AUTHORIZATION, BEARER_PREFIX + token)
                        .header(WORKSPACE_HEADER, workspaceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(serverRequest("system-server-invalid-port", 0)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_PARAM_INVALID"));

        mockMvc.perform(post(API_SERVERS)
                        .header(AUTHORIZATION, BEARER_PREFIX + token)
                        .header(WORKSPACE_HEADER, workspaceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validServer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("system-server-one"));

        mockMvc.perform(post(API_SERVERS)
                        .header(AUTHORIZATION, BEARER_PREFIX + token)
                        .header(WORKSPACE_HEADER, workspaceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(serverRequest("system-server-two", port)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PORT_IN_USE"));
    }

    @Test
    void rolePermissionChangesAreEnforcedForNewAuthenticatedRequests() throws Exception {
        String userToken = registerAndGetToken(uniqueUsername(), "system-test-password");
        long workspaceId = createWorkspace(userToken);
        RoleEntity userRole = roleRepository.findByName("USER").orElseThrow(AssertionError::new);
        List<String> originalPermissions = userRole.getPermissions().stream()
                .map(PermissionEntity::getCode)
                .map(Enum::name)
                .collect(Collectors.toList());
        UpdateRolePermissionsRequest reducedRequest = new UpdateRolePermissionsRequest();
        reducedRequest.setPermissions(originalPermissions.stream()
                .filter(permission -> !Permission.SERVER_CREATE.name().equals(permission))
                .collect(Collectors.toList()));
        UpdateRolePermissionsRequest restoreRequest = new UpdateRolePermissionsRequest();
        restoreRequest.setPermissions(originalPermissions);
        String adminToken = loginAndGetToken("system-admin", "system-admin-password");

        try {
            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                            API_ROLES + "/" + userRole.getId() + "/permissions")
                            .header(AUTHORIZATION, BEARER_PREFIX + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(reducedRequest)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.permissions").value(org.hamcrest.Matchers.not(
                            org.hamcrest.Matchers.hasItem(Permission.SERVER_CREATE.name()))));

            mockMvc.perform(post(API_SERVERS)
                            .header(AUTHORIZATION, BEARER_PREFIX + userToken)
                            .header(WORKSPACE_HEADER, workspaceId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(serverRequest("permission-denied-server", 48080)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("COMMON_FORBIDDEN"));
        } finally {
            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                            API_ROLES + "/" + userRole.getId() + "/permissions")
                            .header(AUTHORIZATION, BEARER_PREFIX + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(restoreRequest)))
                    .andExpect(status().isOk());
        }
    }

    /** 注册走管理员路径（自注册端点已移除）：建号后经 /api/auth/login 换会话。 */
    private String registerAndGetToken(String username, String password) throws Exception {
        userService.register(username, password, username);
        MvcResult result = mockMvc.perform(post(API_AUTH_LOGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ApiResponse.SUCCESS_CODE))
                .andReturn();
        return response(result).path("data").path("token").asText();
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
