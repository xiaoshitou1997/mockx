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
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import io.mockx.common.error.CommonErrorCodeEnum;

@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "MOCKX_LIVE_AGENT_TEST", matches = "true")
class AgentIntegrationTest {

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

    private static final String AUTHORIZATION = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";
    private static final String WORKSPACE_HEADER = "X-Workspace-Id";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper objectMapper;

    @Autowired
    private UserService userService;

    @Test
    void agentCreatesEndpointAndPersistsRunThroughHttpApi() throws Exception {
        String token = registerAndGetToken();
        long workspaceId = createWorkspace(token);
        long serverId = createServer(token, workspaceId);
        long conversationId = createConversation(token, serverId);
        String path = "/live-agent-" + System.nanoTime();

        mockMvc.perform(post("/api/conversations/{id}/messages", conversationId)
                        .header(AUTHORIZATION, BEARER_PREFIX + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Use create_endpoint to create exactly one HTTP endpoint named Live Agent Test with method GET and path " + path + ". Do not create any other resources.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(CommonErrorCodeEnum.COMMON_SUCCESS.getCode()));

        mockMvc.perform(get("/api/conversations/{id}/agent-runs/latest", conversationId)
                        .header(AUTHORIZATION, BEARER_PREFIX + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.completedOperations").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.operations[0].status").value("COMPLETED"));

        mockMvc.perform(get("/api/servers/{id}/endpoints", serverId)
                        .header(AUTHORIZATION, BEARER_PREFIX + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.route.path == '" + path + "')].route.method").value(org.hamcrest.Matchers.hasItem("GET")));
    }

    private String registerAndGetToken() throws Exception {
        String username = "agent" + System.nanoTime();
        userService.register(username, "agent-test-password", "Agent Test");
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"agent-test-password\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return body(result).path("data").path("token").asText();
    }

    private long createWorkspace(String token) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/workspaces")
                        .header(AUTHORIZATION, BEARER_PREFIX + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Agent workspace\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return body(result).path("data").path("id").asLong();
    }

    private long createServer(String token, long workspaceId) throws Exception {
        int port = 50000 + (int) (System.nanoTime() % 10000);
        MvcResult result = mockMvc.perform(post("/api/servers")
                        .header(AUTHORIZATION, BEARER_PREFIX + token)
                        .header(WORKSPACE_HEADER, workspaceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Agent API\",\"protocol\":\"HTTP\",\"host\":\"127.0.0.1\",\"port\":" + port + "}"))
                .andExpect(status().isOk())
                .andReturn();
        return body(result).path("data").path("id").asLong();
    }

    private long createConversation(String token, long serverId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/servers/{id}/conversations", serverId)
                        .header(AUTHORIZATION, BEARER_PREFIX + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Agent import\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return body(result).path("data").path("id").asLong();
    }

    private JsonNode body(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
