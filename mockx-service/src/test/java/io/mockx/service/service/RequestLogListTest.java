package io.mockx.service.service;
import org.junit.jupiter.api.BeforeAll;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.SerializationFeature;
import io.mockx.common.error.ServiceException;
import io.mockx.common.util.JsonUtils;
import io.mockx.common.util.MatchUtils;

import org.springframework.data.domain.Sort;
import java.util.Optional;
import java.util.Collections;
import java.util.Arrays;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.common.web.PageResp;
import io.mockx.service.response.requestlog.PageRequestLogItem;
import io.mockx.service.config.RequestLogProperties;
import io.mockx.service.entity.RequestLogEntity;
import io.mockx.service.repository.RequestLogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.Set;
import java.util.List;
import java.time.Instant;

import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import io.mockx.service.exception.RequestLogErrorCodeEnum;
import io.mockx.service.service.RequestLogPageQuery;
import io.mockx.service.service.RequestLogService;

@ExtendWith(MockitoExtension.class)
class RequestLogListTest {
    @BeforeAll
    static void initMappers() {
        JsonMapper mapper = JsonMapper.builder()
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .build();
        JsonUtils.setMapperForTesting(mapper);
        MatchUtils.setMapperForTesting(mapper);
    }

    @Mock RequestLogRepository requestLogRepository;
    @Mock ThreadPoolTaskExecutor requestLogExecutor;

    @Test
    void pageByServerReturnsSortedViews() {
        RequestLogEntity log1 = new RequestLogEntity();
        log1.setId(1L); log1.setServerId(5L); log1.setProtocol(ProtocolEnum.HTTP);
        log1.setStatus(RequestLogStatusEnum.MATCHED); log1.setDurationMs(10L); log1.setCreatedAt(Instant.now());
        RequestLogEntity log2 = new RequestLogEntity();
        log2.setId(2L); log2.setServerId(5L); log2.setProtocol(ProtocolEnum.HTTP);
        log2.setStatus(RequestLogStatusEnum.MATCHED); log2.setDurationMs(20L); log2.setCreatedAt(Instant.now());

        when(requestLogRepository.findByServerIdOrderByCreatedAtDesc(5L,
                PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt")
                        .and(Sort.by(Sort.Direction.DESC, "id")))))
                .thenReturn(new PageImpl<>(Arrays.asList(log2, log1)));

        RequestLogService service = new RequestLogService(requestLogRepository, requestLogExecutor, null, null, null, null, null, requestLogProperties());
        PageResp<PageRequestLogItem> result = service.pageByServer(new RequestLogPageQuery(5L, 1, 20, null, null));

        assertThat(result.getItems().size()).isEqualTo(2);
        assertThat(result.getItems().get(0).getId()).isEqualTo(2L);
    }

    @Test
    void getRejectsUnknownLog() {
        when(requestLogRepository.findById(99L)).thenReturn(Optional.empty());
        RequestLogService service = new RequestLogService(requestLogRepository, requestLogExecutor, null, null, null, null, null, requestLogProperties());

        ServiceException ex = catchThrowableOfType(() -> service.getForServer(0L, 99L), ServiceException.class);

        assertThat(ex).isNotNull();
        assertThat(ex.getErrorCode()).isEqualTo(RequestLogErrorCodeEnum.REQUEST_LOG_NOT_FOUND);
    }

    @Test
    void recentReturnsLimitedList() {
        RequestLogEntity log = new RequestLogEntity();
        log.setId(1L); log1(log);
        when(requestLogRepository.findByServerIdOrderByCreatedAtDesc(5L,
                PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt")
                        .and(Sort.by(Sort.Direction.DESC, "id")))))
                .thenReturn(new PageImpl<>(Collections.singletonList(log)));

        RequestLogService service = new RequestLogService(requestLogRepository, requestLogExecutor, null, null, null, null, null, requestLogProperties());
        List<PageRequestLogItem> result = service.listRecent(5L, 10);
        assertThat(result.size()).isEqualTo(1);
        assertThat(result.get(0).getId()).isEqualTo(1L);
    }

    private void log1(RequestLogEntity log) {
        log.setServerId(5L); log.setProtocol(ProtocolEnum.HTTP); log.setStatus(RequestLogStatusEnum.MATCHED);
        log.setDurationMs(1L); log.setCreatedAt(Instant.now());
    }

    private RequestLogProperties requestLogProperties() {
        RequestLogProperties properties = new RequestLogProperties();
        properties.setRetentionHours(168);
        return properties;
    }
}
