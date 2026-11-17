package io.mockx.service;

import io.mockx.dto.llm.MockPlan;
import io.mockx.dto.llm.MockPlanEndpoint;
import io.mockx.dto.llm.MockPlanScene;
import io.mockx.entity.ServerEntity;
import io.mockx.enums.ServerStatus;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.util.Collections;
import java.util.LinkedHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MockPlanValidatorTest {
    @Test
    void validateReturnsNotRunWithoutSendingRequests() {
        ServerEntity server = new ServerEntity();
        server.setStatus(ServerStatus.STOPPED);
        MockPlanValidator validator = new MockPlanValidator(mock(RestTemplate.class), mock(EndpointService.class));

        assertEquals("NOT_RUN", validator.validate(server, null,
                new MockPlan("", Collections.emptyList())).getStatus());
    }

    @Test
    void validateChecksExpectedResponseFields() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        when(restTemplate.exchange(any(String.class), any(), any(), org.mockito.ArgumentMatchers.eq(String.class)))
                .thenReturn(ResponseEntity.ok("{\"state\":\"CANCELLED\"}"));
        ServerEntity server = new ServerEntity();
        server.setStatus(ServerStatus.RUNNING);
        server.setHost("127.0.0.1");
        server.setPort(9876);
        MockPlanScene scene = new MockPlanScene("success", "SUCCESS", Collections.emptyMap(), Collections.emptyMap(), 0,
                Collections.emptyMap(), 200, Collections.<String, Object>singletonMap("state", "CANCELLED"));
        MockPlan plan = new MockPlan("", Collections.singletonList(new MockPlanEndpoint("cancel", "POST", "/orders/1/cancel",
                null, null, Collections.singletonList(scene), null)));

        assertEquals("PASSED", new MockPlanValidator(restTemplate, mock(EndpointService.class)).validate(server, null, plan).getStatus());
    }
}
