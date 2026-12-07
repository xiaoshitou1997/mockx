package io.mockx.service.job;

import io.mockx.service.config.RequestLogProperties;
import io.mockx.service.repository.RequestLogRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import io.mockx.service.job.RequestLogCleanupJob;

class RequestLogCleanupJobTest {

    @Test
    void triggerDeletesExpiredLogsThroughTheRepository() {
        RequestLogRepository repository = mock(RequestLogRepository.class);
        when(repository.deleteOlderThan(any(Instant.class))).thenReturn(3);
        RequestLogProperties properties = new RequestLogProperties();
        properties.setRetentionHours(168);
        RequestLogCleanupJob job = new RequestLogCleanupJob(repository, properties);

        job.cleanupExpiredLogs();

        verify(repository).deleteOlderThan(any(Instant.class));
        assertThat(job.failureCount()).isZero();
    }

    @Test
    void repositoryFailureIsCountedNotSwallowedSilently() {
        RequestLogRepository repository = mock(RequestLogRepository.class);
        when(repository.deleteOlderThan(any(Instant.class)))
                .thenThrow(new IllegalStateException("db down"));
        RequestLogProperties properties = new RequestLogProperties();
        properties.setRetentionHours(168);
        RequestLogCleanupJob job = new RequestLogCleanupJob(repository, properties);

        job.cleanupExpiredLogs();

        assertThat(job.failureCount()).isEqualTo(1);
    }
}
