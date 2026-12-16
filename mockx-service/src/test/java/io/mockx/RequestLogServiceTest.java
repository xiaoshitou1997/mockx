package io.mockx;
import org.junit.jupiter.api.BeforeAll;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.SerializationFeature;
import io.mockx.common.util.JsonUtils;
import io.mockx.common.util.MatchUtils;

import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.config.RequestLogProperties;
import io.mockx.service.entity.RequestLogEntity;
import io.mockx.service.service.protocol.log.RequestLogEvent;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import io.mockx.service.repository.RequestLogRepository;
import io.mockx.service.service.RequestLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class RequestLogServiceTest {
    @BeforeAll
    static void initMappers() {
        JsonMapper mapper = JsonMapper.builder()
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .build();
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

        RequestLogEvent event = new RequestLogEvent("trace-1", 1L, 2L, 3L, ProtocolEnum.HTTP,
                requestPayload, new LinkedHashMap<>(), RequestLogStatusEnum.MATCHED, null, 12L);
        new RequestLogService(requestLogRepository, requestLogExecutor, null, null, null, null, null, requestLogProperties()).record(event);

        ArgumentCaptor<RequestLogEntity> captor = ArgumentCaptor.forClass(RequestLogEntity.class);
        verify(requestLogRepository).save(captor.capture());
        RequestLogEntity entity = captor.getValue();
        assertThat(entity.getTraceId()).isEqualTo("trace-1");
        assertThat(entity.getRequestPayload().get("password")).isEqualTo("***");
        Map<?, ?> savedHeaders = (Map<?, ?>) entity.getRequestPayload().get("headers");
        assertThat(savedHeaders.get("Authorization")).isEqualTo("***");
        assertThat(savedHeaders.get("Content-Type")).isEqualTo("application/json");
    }

    private RequestLogProperties requestLogProperties() {
        RequestLogProperties properties = new RequestLogProperties();
        properties.setRetentionHours(168);
        return properties;
    }
}
