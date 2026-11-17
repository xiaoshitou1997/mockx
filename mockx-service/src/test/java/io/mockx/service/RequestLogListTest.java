package io.mockx.service;

import org.springframework.data.domain.Sort;
import java.util.Optional;
import java.util.Collections;
import java.util.Arrays;
import io.mockx.entity.EndpointEntity;
import io.mockx.protocol.log.RequestLogStatus;
import io.mockx.enums.Protocol;
import io.mockx.dto.PageResult;
import io.mockx.dto.requestlog.RequestLogView;
import io.mockx.entity.RequestLogEntity;
import io.mockx.repository.RequestLogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.Set;
import java.util.List;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RequestLogListTest {

    @Mock RequestLogRepository requestLogRepository;
    @Mock ThreadPoolTaskExecutor requestLogExecutor;

    @Test
    void pageByServerReturnsSortedViews() {
        RequestLogEntity log1 = new RequestLogEntity();
        log1.setId(1L); log1.setServerId(5L); log1.setProtocol(Protocol.HTTP);
        log1.setStatus(RequestLogStatus.MATCHED); log1.setDurationMs(10L); log1.setCreatedAt(LocalDateTime.now());
        RequestLogEntity log2 = new RequestLogEntity();
        log2.setId(2L); log2.setServerId(5L); log2.setProtocol(Protocol.HTTP);
        log2.setStatus(RequestLogStatus.MATCHED); log2.setDurationMs(20L); log2.setCreatedAt(LocalDateTime.now());

        when(requestLogRepository.findByServerIdOrderByCreatedAtDesc(5L,
                PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt"))))
                .thenReturn(new PageImpl<>(Arrays.asList(log2, log1)));

        RequestLogService service = new RequestLogService(requestLogRepository, requestLogExecutor);
        PageResult<RequestLogView> result = service.pageByServer(5L, 1, 20, null, null);

        assertEquals(2, result.getRecords().size());
        assertEquals(2L, result.getRecords().get(0).getId());
    }

    @Test
    void getReturnsNullWhenNotFound() {
        when(requestLogRepository.findById(99L)).thenReturn(Optional.empty());
        RequestLogService service = new RequestLogService(requestLogRepository, requestLogExecutor);
        assertEquals(null, service.get(99L));
    }

    @Test
    void recentReturnsLimitedList() {
        RequestLogEntity log = new RequestLogEntity();
        log.setId(1L); log1(log);
        when(requestLogRepository.findByServerIdOrderByCreatedAtDesc(5L,
                PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt"))))
                .thenReturn(new PageImpl<>(Collections.singletonList(log)));

        RequestLogService service = new RequestLogService(requestLogRepository, requestLogExecutor);
        List<RequestLogView> result = service.recent(5L, 10);
        assertEquals(1, result.size());
        assertEquals(1L, result.get(0).getId());
    }

    private void log1(RequestLogEntity log) {
        log.setServerId(5L); log.setProtocol(Protocol.HTTP); log.setStatus(RequestLogStatus.MATCHED);
        log.setDurationMs(1L); log.setCreatedAt(LocalDateTime.now());
    }
}
