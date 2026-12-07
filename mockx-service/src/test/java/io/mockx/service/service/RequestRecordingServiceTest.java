package io.mockx.service.service;

import io.mockx.service.enums.ProtocolEnum;
import io.mockx.service.response.requestlog.RecordRequestResponse;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.RequestLogEntity;
import io.mockx.service.entity.SceneEntity;
import io.mockx.common.error.ServiceException;
import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.repository.RequestLogRepository;
import io.mockx.service.repository.SceneRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import io.mockx.service.exception.RequestLogErrorCodeEnum;
import io.mockx.service.service.RequestRecordingService;
import io.mockx.service.service.ServerManager;
import io.mockx.service.service.ServerService;

@ExtendWith(MockitoExtension.class)
class RequestRecordingServiceTest {

    @Mock RequestLogRepository requestLogRepository;
    @Mock EndpointRepository endpointRepository;
    @Mock SceneRepository sceneRepository;
    @Mock ServerService serverService;
    @Mock ServerManager serverManager;

    private RequestRecordingService service() {
        return new RequestRecordingService(requestLogRepository, endpointRepository, sceneRepository, serverService, serverManager);
    }

    private RequestLogEntity log(Map<String, Object> payload, ProtocolEnum protocol, long serverId) {
        RequestLogEntity log = new RequestLogEntity();
        log.setId(11L); log.setServerId(serverId); log.setProtocol(protocol);
        log.setRequestPayload(payload);
        log.setResponsePayload(new LinkedHashMap<>());
        return log;
    }

    private Map<String, Object> payloadWithRoute() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("route", mapOf("method", "POST", "path", "/api/x"));
        payload.put("query_params", mapOf("env", "dev"));
        payload.put("body", mapOf("a", 1));
        return payload;
    }

    @Test
    void recordUsesExistingEndpoint() {
        Map<String, Object> route = mapOf("method", "POST", "path", "/api/x");
        RequestLogEntity log = log(payloadWithRoute(), ProtocolEnum.HTTP, 1L);
        when(serverService.getWritableOrThrow(1L)).thenReturn(null);
        when(requestLogRepository.findById(11L)).thenReturn(Optional.of(log));
        EndpointEntity existing = new EndpointEntity();
        existing.setId(3L); existing.setRoute(route);
        when(endpointRepository.findByServerIdOrderByIdDesc(1L)).thenReturn(Collections.singletonList(existing));
        when(sceneRepository.save(any(SceneEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(serverService.getOrThrow(1L)).thenReturn(null);

        RecordRequestResponse stub = service().record(1L, 11L);

        assertThat(stub.getEndpointId()).isEqualTo(3L);
        verify(serverManager).apply(null);
    }

    @Test
    void recordCreatesEndpointWhenRouteMissing() {
        RequestLogEntity log = log(payloadWithRoute(), ProtocolEnum.HTTP, 1L);
        when(serverService.getWritableOrThrow(1L)).thenReturn(null);
        when(requestLogRepository.findById(11L)).thenReturn(Optional.of(log));
        when(endpointRepository.findByServerIdOrderByIdDesc(1L)).thenReturn(Collections.emptyList());
        when(endpointRepository.save(any(EndpointEntity.class))).thenAnswer(inv -> {
            EndpointEntity e = inv.getArgument(0); e.setId(8L); return e;
        });
        when(sceneRepository.save(any(SceneEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(serverService.getOrThrow(1L)).thenReturn(null);

        RecordRequestResponse stub = service().record(1L, 11L);

        assertThat(stub.getEndpointId()).isEqualTo(8L);
        org.mockito.ArgumentCaptor<EndpointEntity> captor = org.mockito.ArgumentCaptor.forClass(EndpointEntity.class);
        verify(endpointRepository).save(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo("POST /api/x");
    }

    @Test
    void recordThrowsWhenLogServerMismatch() {
        RequestLogEntity log = log(payloadWithRoute(), ProtocolEnum.HTTP, 2L);
        when(serverService.getWritableOrThrow(1L)).thenReturn(null);
        when(requestLogRepository.findById(11L)).thenReturn(Optional.of(log));
        ServiceException e = catchThrowableOfType(() -> service().record(1L, 11L), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(RequestLogErrorCodeEnum.ONLY_RECORD_OWN_SERVER);
    }

    @Test
    void recordAcceptsNonHttpProtocols() {
        Map<String, Object> route = mapOf("command_id", "submit_sm");
        RequestLogEntity smppLog = log(mapOf("route", route, "body", mapOf("temp", 22)), ProtocolEnum.SMPP, 1L);
        when(serverService.getWritableOrThrow(1L)).thenReturn(null);
        when(requestLogRepository.findById(11L)).thenReturn(Optional.of(smppLog));
        when(endpointRepository.findByServerIdOrderByIdDesc(1L)).thenReturn(Collections.emptyList());
        when(endpointRepository.save(any(EndpointEntity.class))).thenAnswer(inv -> {
            EndpointEntity e = inv.getArgument(0); e.setId(6L); return e;
        });
        when(sceneRepository.save(any(SceneEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(serverService.getOrThrow(1L)).thenReturn(null);

        RecordRequestResponse stub = service().record(1L, 11L);

        assertThat(stub.getEndpointId()).isEqualTo(6L);
        verify(serverManager).apply(null);
    }

    @Test
    void recordThrowsWhenRouteMissingInPayload() {
        RequestLogEntity log = log(mapOf("body", "x"), ProtocolEnum.HTTP, 1L);
        when(serverService.getWritableOrThrow(1L)).thenReturn(null);
        when(requestLogRepository.findById(11L)).thenReturn(Optional.of(log));
        ServiceException e = catchThrowableOfType(() -> service().record(1L, 11L), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(RequestLogErrorCodeEnum.NO_RECORDABLE_ROUTE);
    }

    @Test
    void recordThrowsWhenLogNotFound() {
        when(serverService.getWritableOrThrow(1L)).thenReturn(null);
        when(requestLogRepository.findById(99L)).thenReturn(Optional.empty());
        ServiceException e = catchThrowableOfType(() -> service().record(1L, 99L), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(RequestLogErrorCodeEnum.REQUEST_LOG_NOT_FOUND);
    }

    @Test
    void recordBuildsConditionWithQueryAndBody() {
        RequestLogEntity log = log(payloadWithRoute(), ProtocolEnum.HTTP, 1L);
        when(serverService.getWritableOrThrow(1L)).thenReturn(null);
        when(requestLogRepository.findById(11L)).thenReturn(Optional.of(log));
        EndpointEntity existing = new EndpointEntity();
        existing.setId(3L); existing.setRoute(mapOf("method", "POST", "path", "/api/x"));
        when(endpointRepository.findByServerIdOrderByIdDesc(1L)).thenReturn(Collections.singletonList(existing));
        when(serverService.getOrThrow(1L)).thenReturn(null);

        service().record(1L, 11L);

        org.mockito.ArgumentCaptor<SceneEntity> captor = org.mockito.ArgumentCaptor.forClass(SceneEntity.class);
        verify(sceneRepository).save(captor.capture());
        SceneEntity saved = captor.getValue();
        assertThat(saved.getName()).isEqualTo("recorded-11");
        Map<String, Object> condition = saved.getCondition();
        assertThat(condition.get("route")).isNotNull();
        assertThat(condition.containsKey("query_params")).isTrue();
        assertThat(condition.containsKey("body")).isTrue();
    }

    private static Map<String, Object> mapOf(Object... entries) {
        Map<String, Object> r = new LinkedHashMap<>();
        for (int i = 0; i < entries.length; i += 2) r.put((String) entries[i], entries[i + 1]);
        return r;
    }
}
