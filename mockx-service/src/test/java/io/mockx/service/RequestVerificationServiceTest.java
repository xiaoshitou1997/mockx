package io.mockx.service;

import io.mockx.dto.requestlog.VerificationResult;
import io.mockx.dto.requestlog.VerifyRequest;
import io.mockx.entity.RequestLogEntity;
import io.mockx.repository.RequestLogRepository;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RequestVerificationServiceTest {

    @Mock RequestLogRepository requestLogRepository;
    @Mock ServerService serverService;

    @Test
    void verifyCountsMatches() {
        VerifyRequest req = new VerifyRequest();
        req.setCondition(mapOf("route", mapOf("method", "GET", "path", "/api/hello")));
        when(requestLogRepository.findRecentByServerId(eq(1L), any(Pageable.class))).thenReturn(Arrays.asList(
                log("GET", "/api/hello"),
                log("GET", "/api/hello"),
                log("GET", "/api/other")));

        RequestVerificationService svc = new RequestVerificationService(requestLogRepository, serverService);
        VerificationResult result = svc.verify(1L, req);

        assertEquals(2, result.getMatchedCount());
        assertTrue(result.isMatches());
    }

    @Test
    void exactlyConstraint() {
        VerifyRequest req = new VerifyRequest();
        req.setCondition(mapOf("method", "GET"));
        req.setExactly(2L);
        when(requestLogRepository.findRecentByServerId(eq(1L), any(Pageable.class))).thenReturn(allGet());

        RequestVerificationService svc = new RequestVerificationService(requestLogRepository, serverService);
        assertTrue(svc.verify(1L, req).isMatches());

        req.setExactly(3L);
        assertFalse(svc.verify(1L, req).isMatches());
    }

    @Test
    void minMaxConstraints() {
        VerifyRequest req = new VerifyRequest();
        req.setCondition(mapOf("method", "GET"));
        req.setMinCount(1L);
        req.setMaxCount(5L);
        when(requestLogRepository.findRecentByServerId(eq(1L), any(Pageable.class))).thenReturn(allGet());

        RequestVerificationService svc = new RequestVerificationService(requestLogRepository, serverService);
        assertTrue(svc.verify(1L, req).isMatches());

        req.setMaxCount(1L);
        assertFalse(svc.verify(1L, req).isMatches());
    }

    @Test
    void noConditionMatchesAll() {
        VerifyRequest req = new VerifyRequest();
        when(requestLogRepository.findRecentByServerId(eq(1L), any(Pageable.class))).thenReturn(allGet());

        RequestVerificationService svc = new RequestVerificationService(requestLogRepository, serverService);
        VerificationResult result = svc.verify(1L, req);
        assertEquals(3, result.getMatchedCount());
        assertTrue(result.isMatches());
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