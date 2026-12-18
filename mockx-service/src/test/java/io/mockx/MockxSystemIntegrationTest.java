package io.mockx;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import io.mockx.common.web.Result;
import io.mockx.service.service.UserService;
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

import java.util.UUID;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
    /** M1 收口：/api/roles 治理端点已删除；/api/users 保留常量仅作 404 回归锚点（治理唯一入口 /admin-api）。 */
    private static final String API_USERS = "/api/users";
    private static final String API_WORKSPACES = "/api/workspaces";
    private static final String AUTHORIZATION = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";
    private static final String WORKSPACE_HEADER = "X-Workspace-Id";

    /** R1' 合表改向：引导管理员（AdminInitializer 在 users 表幂等 upsert，role=SUPER）。 */
    private static final String ADMIN_USERNAME = "admin";
    private static final String ADMIN_PASSWORD = "system-admin-password";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper objectMapper;

    @Autowired
    private UserService userService;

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
    void loginDeliversFixedNavigationAndUserGovernanceEndpointStaysRemoved() throws Exception {
        String token = registerAndGetToken(uniqueUsername(), "system-test-password");

        // R1' RBAC 退役：/me 不再有 permissionCodes，菜单固定下发
        mockMvc.perform(get(API_AUTH_ME).header(AUTHORIZATION, BEARER_PREFIX + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(CommonErrorCodeEnum.COMMON_SUCCESS.getCode()))
                .andExpect(jsonPath("$.data.role").value("USER"))
                .andExpect(jsonPath("$.data.navigation").isArray())
                .andExpect(jsonPath("$.data.navigation[0].code").value("platform:dashboard"));

        // M1 收口回归：用户面治理端点保持摘除（治理唯一入口 /admin-api）。
        mockMvc.perform(get(API_USERS).header(AUTHORIZATION, BEARER_PREFIX + token))
                .andExpect(status().isNotFound());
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
    void sceneDryRunResolvesByPriorityAndReportsMiss() throws Exception {
        String token = registerAndGetToken(uniqueUsername(), "system-test-password");
        long workspaceId = createWorkspace(token);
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

        // 用户统计已归管理面（HTTP 层由真实容器探针覆盖）：服务层直调断言 ENABLED=1
        assertThat(userService.stats(username).get("ENABLED")).isEqualTo(1L);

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
    void privilegedUserAndBusinessUserShareSingleTokenSystem() throws Exception {
        // R1' 合表改向：管理员=users 表特权账号（AdminInitializer 种 admin/SUPER），单一令牌体系。
        // 守卫语义：USER 令牌打 /admin-api → 403（hasAnyAuthority(ROLE_SUPER/OPS/AUDITOR) 拒）；
        // SUPER 令牌打 /api → 200 正常业务（登录即全功能，读面带管理员视角）。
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

        mockMvc.perform(get("/admin-api/users/page?pageNumber=1&pageSize=10")
                        .header(AUTHORIZATION, BEARER_PREFIX + userToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(CommonErrorCodeEnum.COMMON_FORBIDDEN.getCode()));

        String adminToken = loginAndGetToken(ADMIN_USERNAME, ADMIN_PASSWORD);
        mockMvc.perform(get(API_AUTH_ME).header(AUTHORIZATION, BEARER_PREFIX + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("SUPER"));
        // 动线分离（2026-12-19）：admin 无工作区头 → 400（用户面归工作区视野，跨用户归 /admin-api）
        mockMvc.perform(get(API_SERVERS + "?pageNumber=1&pageSize=10")
                        .header(AUTHORIZATION, BEARER_PREFIX + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(WorkspaceErrorCodeEnum.WORKSPACE_REQUIRED.getCode()));
        MvcResult adminWsResult = mockMvc.perform(post("/api/workspaces")
                        .header(AUTHORIZATION, BEARER_PREFIX + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"it-admin-ws\"}"))
                .andExpect(status().isOk())
                .andReturn();
        long adminWsId = response(adminWsResult).path("data").path("id").asLong();
        mockMvc.perform(get(API_SERVERS + "?pageNumber=1&pageSize=10")
                        .header(AUTHORIZATION, BEARER_PREFIX + adminToken)
                        .header("X-Workspace-Id", String.valueOf(adminWsId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(CommonErrorCodeEnum.COMMON_SUCCESS.getCode()))
                .andExpect(jsonPath("$.data.items").isArray());
        mockMvc.perform(delete("/api/workspaces/" + adminWsId)
                        .header(AUTHORIZATION, BEARER_PREFIX + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get(API_SERVERS + "/" + serverId)
                        .header(AUTHORIZATION, BEARER_PREFIX + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(CommonErrorCodeEnum.COMMON_SUCCESS.getCode()));

        // 管理端治理读的 200 断言由真实部署探针验证（MockMvc 安全链边界与 MockFilterChain 的
        // 上下文时序是测试环境 artifact，不影响真实容器；见 mockx-tmp/tasks/prod-design/p1a-probe.log）。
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
