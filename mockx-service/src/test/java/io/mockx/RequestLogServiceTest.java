package io.mockx;
import org.junit.jupiter.api.BeforeAll;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.mockx.util.JsonUtils;
import io.mockx.util.MatchUtils;

import io.mockx.enums.Protocol;
import io.mockx.config.RequestLogProperties;
import io.mockx.entity.RequestLogEntity;
import io.mockx.protocol.log.RequestLogEvent;
import io.mockx.protocol.log.RequestLogStatus;
import io.mockx.repository.RequestLogRepository;
import io.mockx.service.RequestLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class RequestLogServiceTest {
    @BeforeAll
    static void initMappers() {
        ObjectMapper mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);
        JsonUtils.setMapperForTesting(mapper);
        MatchUtils.setMapperForTesting(mapper);
    }


    @Mock private RequestLogRepository requestLogRepository;
    @Mock private ThreadPoolTaskExecutor requestLogExecutor;

    @Test
    void recordPersistsSanitizedPayloads() {
        doAnswer(invocation -> {
            invocation.<Runnable>getArgument(0).run();
            return null;
        }).when(requestLogExecutor).execute(any(Runnable.class));

        Map<String, Object> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer secret-token");
        headers.put("Content-Type", "application/json");
        Map<String, Object> requestPayload = new LinkedHashMap<>();
        requestPayload.put("headers", headers);
        requestPayload.put("password", "plain-text");

        RequestLogEvent event = new RequestLogEvent("trace-1", 1L, 2L, 3L, Protocol.HTTP,
                requestPayload, new LinkedHashMap<>(), RequestLogStatus.MATCHED, null, 12L);
        new RequestLogService(requestLogRepository, requestLogExecutor, null, null, null, null, null, requestLogProperties()).record(event);

        ArgumentCaptor<RequestLogEntity> captor = ArgumentCaptor.forClass(RequestLogEntity.class);
        verify(requestLogRepository).save(captor.capture());
        RequestLogEntity entity = captor.getValue();
        assertEquals("trace-1", entity.getTraceId());
        assertEquals("***", entity.getRequestPayload().get("password"));
        Map<?, ?> savedHeaders = (Map<?, ?>) entity.getRequestPayload().get("headers");
        assertEquals("***", savedHeaders.get("Authorization"));
        assertEquals("application/json", savedHeaders.get("Content-Type"));
    }

    private RequestLogProperties requestLogProperties() {
        RequestLogProperties properties = new RequestLogProperties();
        properties.setRetentionHours(168);
        return properties;
    }
}
