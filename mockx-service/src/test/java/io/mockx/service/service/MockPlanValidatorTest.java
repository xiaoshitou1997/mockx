package io.mockx.service.service;

import io.mockx.service.response.llm.MockPlan;
import io.mockx.service.response.llm.MockPlanEndpoint;
import io.mockx.service.response.llm.MockPlanScene;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.entity.enums.ServerStatusEnum;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.util.Collections;
import java.util.LinkedHashMap;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.service.EndpointService;
import io.mockx.service.service.MockPlanValidator;

class MockPlanValidatorTest {
    @Test
    void validateReturnsNotRunWithoutSendingRequests() {
        ServerEntity server = new ServerEntity();
        server.setStatus(ServerStatusEnum.STOPPED);
        RestClient.Builder builder = mock(RestClient.Builder.class);
        MockPlanValidator validator = new MockPlanValidator(builder, mock(EndpointService.class));

        assertThat(validator.validate(server, null, new MockPlan("", Collections.emptyList())).getStatus()).isEqualTo("NOT_RUN");
    }

    @Test
    void validateChecksExpectedResponseFields() {
        RestClient restClient = mock(RestClient.class);
        RestClient.RequestBodyUriSpec uriSpec = mock(RestClient.RequestBodyUriSpec.class);
        RestClient.RequestBodySpec bodySpec = mock(RestClient.RequestBodySpec.class);
        RestClient.ResponseSpec responseSpec = mock(RestClient.ResponseSpec.class);
        Mockito.doReturn(uriSpec).when(restClient).method(Mockito.any(HttpMethod.class));
        Mockito.doReturn(bodySpec).when(uriSpec).uri(Mockito.any(URI.class));
        Mockito.doReturn(bodySpec).when(bodySpec).headers(Mockito.any());
        Mockito.doReturn(bodySpec).when(bodySpec).body(Mockito.nullable(Object.class));
        Mockito.doReturn(responseSpec).when(bodySpec).retrieve();
        Mockito.doReturn(ResponseEntity.ok("{\"state\":\"CANCELLED\"}"))
                .when(responseSpec).toEntity(String.class);
        RestClient.Builder builder = mock(RestClient.Builder.class);
        Mockito.when(builder.build()).thenReturn(restClient);
        ServerEntity server = new ServerEntity();
        server.setStatus(ServerStatusEnum.RUNNING);
        server.setHost("127.0.0.1");
        server.setPort(9876);
        MockPlanScene scene = new MockPlanScene("success", "SUCCESS", Collections.emptyMap(), Collections.emptyMap(), 0,
                Collections.emptyMap(), 200, Collections.<String, Object>singletonMap("state", "CANCELLED"));
        MockPlan plan = new MockPlan("", Collections.singletonList(new MockPlanEndpoint("cancel", "POST", "/orders/1/cancel",
                null, null, Collections.singletonList(scene), null)));

        String status = new MockPlanValidator(builder, mock(EndpointService.class)).validate(server, null, plan).getStatus();
        Mockito.verify(restClient).method(Mockito.any(HttpMethod.class));
        Mockito.verify(uriSpec).uri(Mockito.any(URI.class));
        Mockito.verify(bodySpec).headers(Mockito.any());
        Mockito.verify(bodySpec).body(Mockito.nullable(Object.class));
        Mockito.verify(bodySpec).retrieve();
        Mockito.verify(responseSpec).toEntity(String.class);
        assertThat(status).isEqualTo("PASSED");
    }
}
