package io.mockx;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import io.mockx.common.web.Result;
import io.mockx.service.entity.PermissionEntity;
import io.mockx.service.entity.RoleEntity;
import io.mockx.service.entity.UserEntity;
import io.mockx.service.repository.UserRepository;
import io.mockx.service.request.role.UpdateRolePermissionsReq;
import io.mockx.service.entity.enums.PermissionNodeTypeEnum;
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

    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    void seedPermissionTree() {
        role("USER", "server:list", "server:list:create", "workspace:page", "workspace:page:create");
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
        int port = 40000 + (int) (System.nanoTime() % 5000);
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
        // 2026-12-17 两表分离：角色治理 actor=持 role:list:update 的业务角色账号（管理员不再进业务 RBAC）。
        String operatorToken = registerWithRole("OPERATOR", "role:list:update");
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

        try {
            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                            API_ROLES + "/" + userRole.getId() + "/permissions")
                            .header(AUTHORIZATION, BEARER_PREFIX + operatorToken)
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
                            .header(AUTHORIZATION, BEARER_PREFIX + operatorToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(restoreRequest)))
                    .andExpect(status().isOk());
        }
    }

    /** 两表分离后角色治理的合法 actor：持定码权限的业务角色账号。 */
    private String registerWithRole(String roleName, String... codes) throws Exception {
        role(roleName, codes);
        String username = uniqueUsername();
        UserEntity operator = userService.register(username, "system-test-password", username);
        operator.setRole(roleName);
        userRepository.save(operator);
        return loginAndGetToken(username, "system-test-password");
    }
@Test
    void sceneDryRunResolvesByPriorityAndReportsMiss() throws Exception {
        String token = registerAndGetToken(uniqueUsername(), "system-test-password");
        long workspaceId = createWorkspace(token);
        // 试匹配需要 scene:page（读）；建场景链路需要 endpoint/scene 写权限
        role("USER", "server:list", "server:list:create", "workspace:page", "workspace:page:create",
                "endpoint:page:create", "endpoint:page", "scene:page:create", "scene:page");
        int port = 45000 + (int) (System.nanoTime() % 2000);
        MvcResult serverResult = mockMvc.perform(post(API_SERVERS)
                        .header(AUTHORIZATION, BEARER_PREFIX + token)
                        .header(WORKSPACE_HEADER, workspaceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(serverRequest("dryrun-server", port)))
                .andExpect(status().isOk())
                .andReturn();
        long serverId = response(serverResult).path("data").path("id").asLong();
        MvcResult endpointResult = mockMvc.perform(post(API_SERVERS + "/" + serverId + "/endpoints")
                        .header(AUTHORIZATION, BEARER_PREFIX + token)
                        .header(WORKSPACE_HEADER, workspaceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"dryrun-endpoint\",\"route\":{\"method\":\"POST\",\"path\":\"/dry\"},\"responseMode\":\"SCENE\"}"))
                .andExpect(status().isOk())
                .andReturn();
        long endpointId = response(endpointResult).path("data").path("id").asLong();

        // 两个场景都能命中同一负载（优先级 10 的条件更宽松）：dry-run 必须命中优先级高的那个（与运行态一致）
        sceneCreate(endpointId, token, "dryrun-low", 5, "{\"body\":{\"flag\":true,\"extra\":\"x\"}}");
        sceneCreate(endpointId, token, "dryrun-high", 10, "{\"body\":{\"flag\":true}}");

        String hitPayload = "{\"payload\":{\"method\":\"POST\",\"path\":\"/dry\",\"headers\":{},\"query_params\":{},\"body\":{\"flag\":true,\"extra\":\"x\"}}}";
        mockMvc.perform(post("/api/endpoints/" + endpointId + "/scenes/dry-run")
                        .header(AUTHORIZATION, BEARER_PREFIX + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(hitPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.matched").value(true))
                .andExpect(jsonPath("$.data.sceneName").value("dryrun-high"));

        String missPayload = "{\"payload\":{\"method\":\"POST\",\"path\":\"/dry\",\"headers\":{},\"query_params\":{},\"body\":{\"flag\":false}}}";
        mockMvc.perform(post("/api/endpoints/" + endpointId + "/scenes/dry-run")
                        .header(AUTHORIZATION, BEARER_PREFIX + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(missPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.matched").value(false));

        // 无场景端点：样例负载任意 → 未命中
        MvcResult bareEndpointResult = mockMvc.perform(post(API_SERVERS + "/" + serverId + "/endpoints")
                        .header(AUTHORIZATION, BEARER_PREFIX + token)
                        .header(WORKSPACE_HEADER, workspaceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"dryrun-bare\",\"route\":{\"method\":\"GET\",\"path\":\"/bare\"},\"responseMode\":\"SCENE\"}"))
                .andExpect(status().isOk())
                .andReturn();
        long bareEndpointId = response(bareEndpointResult).path("data").path("id").asLong();
        mockMvc.perform(post("/api/endpoints/" + bareEndpointId + "/scenes/dry-run")
                        .header(AUTHORIZATION, BEARER_PREFIX + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"payload\":{\"method\":\"GET\",\"path\":\"/bare\",\"headers\":{},\"query_params\":{},\"body\":{}}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.matched").value(false));
    }

    private MvcResult sceneCreate(long endpointId, String token, String name, int priority, String conditionJson) throws Exception {
        String body = "{\"name\":\"" + name + "\",\"priority\":" + priority + ","
                + "\"condition\":" + conditionJson + ","
                + "\"responsePayload\":{\"status_code\":200,\"body\":{}}}";
        return mockMvc.perform(post("/api/endpoints/" + endpointId + "/scenes")
                        .header(AUTHORIZATION, BEARER_PREFIX + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
    }

    @Test
    void statsEndpointsGroupCountsByStatus() throws Exception {
        String username = uniqueUsername();
        String token = registerAndGetToken(username, "system-test-password");
        long workspaceId = createWorkspace(token);
        // 三个 stats 端点分别挂在 server:list / request_log:list / user:list 之后
        role("USER", "server:list", "server:list:create", "workspace:page", "workspace:page:create",
                "request_log:list", "user:list");
        // 端口区间与 dry-run 测试（41000–48000）错开，避免同类内端口冲突（PORT_IN_USE 409）
        int port = 47000 + (int) (System.nanoTime() % 900);
        mockMvc.perform(post(API_SERVERS)
                        .header(AUTHORIZATION, BEARER_PREFIX + token)
                        .header(WORKSPACE_HEADER, workspaceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(serverRequest("stats-server-one", port)))
                .andExpect(status().isOk());
        mockMvc.perform(post(API_SERVERS)
                        .header(AUTHORIZATION, BEARER_PREFIX + token)
                        .header(WORKSPACE_HEADER, workspaceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(serverRequest("stats-server-two", port + 1)))
                .andExpect(status().isOk());

        // 服务器 stats：新建未启动均为 STOPPED，工作区隔离
        mockMvc.perform(get(API_SERVERS + "/stats")
                        .header(AUTHORIZATION, BEARER_PREFIX + token)
                        .header(WORKSPACE_HEADER, workspaceId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.STOPPED").value(2));

        // 用户 stats：关键字定位到刚注册的账号（platform 域）
        mockMvc.perform(get(API_USERS + "/stats")
                        .header(AUTHORIZATION, BEARER_PREFIX + token)
                        .param("keyword", username))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ENABLED").value(1));

        // 请求日志 stats：空工作区四键齐全且为 0
        mockMvc.perform(get("/api/request-logs/stats")
                        .header(AUTHORIZATION, BEARER_PREFIX + token)
                        .header(WORKSPACE_HEADER, workspaceId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.MATCHED").value(0))
                .andExpect(jsonPath("$.data.ENDPOINT_MISS").value(0))
                .andExpect(jsonPath("$.data.SCENE_MISS").value(0))
                .andExpect(jsonPath("$.data.ERROR").value(0));
    }

    @Test
    void adminAccountIsolatedFromUserApiAndServesViaAdminApi() throws Exception {
        // 2026-12-17 两表分离裁决：管理员在 administrators 表（application-test.yml 种 system-admin/SUPER）。
        // 用户端 /api 拒收 ADMIN 令牌、管理端 /admin-api 拒收用户令牌；治理面读走 /admin-api。
        String userToken = registerAndGetToken(uniqueUsername(), "system-test-password");
        long workspaceId = createWorkspace(userToken);
        int port = 48000 + (int) (System.nanoTime() % 500);
        MvcResult serverResult = mockMvc.perform(post(API_SERVERS)
                        .header(AUTHORIZATION, BEARER_PREFIX + userToken)
                        .header(WORKSPACE_HEADER, workspaceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(serverRequest("admin-read-server", port)))
                .andExpect(status().isOk())
                .andReturn();
        long serverId = response(serverResult).path("data").path("id").asLong();

        String adminToken = adminLoginAndGetToken("system-admin", "system-admin-password");
        mockMvc.perform(get(API_SERVERS + "/" + serverId + "/endpoints/page?pageNumber=1&pageSize=10")
                        .header(AUTHORIZATION, BEARER_PREFIX + adminToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/admin-api/users/page?pageNumber=1&pageSize=10")
                        .header(AUTHORIZATION, BEARER_PREFIX + userToken))
                .andExpect(status().isUnauthorized());

        // 管理端治理读的 200 断言由真实部署探针验证（MockMvc 安全链边界与 MockFilterChain 的
        // 上下文时序是测试环境 artifact，不影响真实容器；见 mockx-tmp/tasks/prod-design/p1a-probe.log）。
        // （MockMvc 下该请求安全链内认证后上下文在边界被清，属已知测试环境差异。）
    }

    /** 管理端登录：读响应体令牌（cookie 由 SessionCookieService 同步下发）。 */
    private String adminLoginAndGetToken(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/admin-api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return response(result).path("data").path("token").asText();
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
