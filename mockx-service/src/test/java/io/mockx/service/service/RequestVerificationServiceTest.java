package io.mockx.service.service;

import io.mockx.service.response.requestlog.VerifyServerRequestsResponse;
import io.mockx.service.request.requestlog.VerifyServerRequestsRequest;
import io.mockx.service.entity.RequestLogEntity;
import io.mockx.service.repository.RequestLogRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.service.RequestVerificationService;
import io.mockx.service.service.ServerService;

@ExtendWith(MockitoExtension.class)
class RequestVerificationServiceTest {

    @Mock RequestLogRepository requestLogRepository;
    @Mock ServerService serverService;

    @Test
    void verifyCountsMatches() {
        VerifyServerRequestsRequest req = new VerifyServerRequestsRequest();
        req.setCondition(mapOf("route", mapOf("method", "GET", "path", "/api/hello")));
        when(requestLogRepository.findRecentByServerId(eq(1L), any(Pageable.class))).thenReturn(Arrays.asList(
                log("GET", "/api/hello"),
                log("GET", "/api/hello"),
                log("GET", "/api/other")));

        RequestVerificationService svc = new RequestVerificationService(requestLogRepository, serverService);
        VerifyServerRequestsResponse result = svc.verifyRequest(1L, req);

        assertThat(result.getMatchedCount()).isEqualTo(2);
        assertThat(result.isMatches()).isTrue();
    }

    @Test
    void exactlyConstraint() {
        VerifyServerRequestsRequest req = new VerifyServerRequestsRequest();
        req.setCondition(mapOf("method", "GET"));
        req.setExactly(2L);
        when(requestLogRepository.findRecentByServerId(eq(1L), any(Pageable.class))).thenReturn(allGet());

        RequestVerificationService svc = new RequestVerificationService(requestLogRepository, serverService);
        assertThat(svc.verifyRequest(1L, req).isMatches()).isTrue();

        req.setExactly(3L);
        assertThat(svc.verifyRequest(1L, req).isMatches()).isFalse();
    }

    @Test
    void minMaxConstraints() {
        VerifyServerRequestsRequest req = new VerifyServerRequestsRequest();
        req.setCondition(mapOf("method", "GET"));
        req.setMinCount(1L);
        req.setMaxCount(5L);
        when(requestLogRepository.findRecentByServerId(eq(1L), any(Pageable.class))).thenReturn(allGet());

        RequestVerificationService svc = new RequestVerificationService(requestLogRepository, serverService);
        assertThat(svc.verifyRequest(1L, req).isMatches()).isTrue();

        req.setMaxCount(1L);
        assertThat(svc.verifyRequest(1L, req).isMatches()).isFalse();
    }

    @Test
    void noConditionMatchesAll() {
        VerifyServerRequestsRequest req = new VerifyServerRequestsRequest();
        when(requestLogRepository.findRecentByServerId(eq(1L), any(Pageable.class))).thenReturn(allGet());

        RequestVerificationService svc = new RequestVerificationService(requestLogRepository, serverService);
        VerifyServerRequestsResponse result = svc.verifyRequest(1L, req);
        assertThat(result.getMatchedCount()).isEqualTo(3);
        assertThat(result.isMatches()).isTrue();
    }

    private static RequestLogEntity log(String method, String path) {
        RequestLogEntity e = new RequestLogEntity();
        e.setRequestPayload(mapOf("method", method, "route", mapOf("method", method, "path", path)));
        return e;
    }

    private static List<RequestLogEntity> allGet() {
        return Arrays.asList(
                log("GET", "/a"),
                log("GET", "/b"),
                log("POST", "/c"));
    }

    private static Map<String, Object> mapOf(Object... kvs) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kvs.length; i += 2) m.put((String) kvs[i], kvs[i + 1]);
        return m;
    }
}
