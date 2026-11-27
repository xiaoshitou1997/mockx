package io.mockx.service;

import io.mockx.dto.llm.MockPlan;
import io.mockx.dto.llm.MockPlanEndpoint;
import io.mockx.dto.llm.MockPlanScene;
import io.mockx.entity.ServerEntity;
import io.mockx.enums.ServerStatus;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

import java.net.URI;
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
        RestClient.Builder builder = mock(RestClient.Builder.class);
        MockPlanValidator validator = new MockPlanValidator(builder, mock(EndpointService.class));

        assertEquals("NOT_RUN", validator.validate(server, null,
                new MockPlan("", Collections.emptyList())).getStatus());
    }

    @Test
    void validateChecksExpectedResponseFields() {
        // 逐链显式接线（doReturn），镜像生产调用序列：
        // method → uri → headers → body → retrieve → toEntity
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
        server.setStatus(ServerStatus.RUNNING);
        server.setHost("127.0.0.1");
        server.setPort(9876);
        MockPlanScene scene = new MockPlanScene("success", "SUCCESS", Collections.emptyMap(), Collections.emptyMap(), 0,
                Collections.emptyMap(), 200, Collections.<String, Object>singletonMap("state", "CANCELLED"));
        MockPlan plan = new MockPlan("", Collections.singletonList(new MockPlanEndpoint("cancel", "POST", "/orders/1/cancel",
                null, null, Collections.singletonList(scene), null)));

        String status = new MockPlanValidator(builder, mock(EndpointService.class)).validate(server, null, plan).getStatus();
        // 链路契约（先于结果断言，便于定位断点）：探测请求确实走完整链并取回响应实体
        Mockito.verify(restClient).method(Mockito.any(HttpMethod.class));
        Mockito.verify(uriSpec).uri(Mockito.any(URI.class));
        Mockito.verify(bodySpec).headers(Mockito.any());
        Mockito.verify(bodySpec).body(Mockito.nullable(Object.class));
        Mockito.verify(bodySpec).retrieve();
        Mockito.verify(responseSpec).toEntity(String.class);
        assertEquals("PASSED", status);
    }
}
