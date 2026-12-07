package io.mockx.service.job;

import io.mockx.service.config.RequestLogProperties;
import io.mockx.service.repository.RequestLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.temporal.ChronoUnit;
import java.time.Instant;
import io.mockx.service.job.AbstractJob;


@Component
public class RequestLogCleanupJob extends AbstractJob {

    private static final Logger log = LoggerFactory.getLogger(RequestLogCleanupJob.class);

    private final RequestLogRepository requestLogRepository;
    private final RequestLogProperties requestLogProperties;

    public RequestLogCleanupJob(RequestLogRepository requestLogRepository, RequestLogProperties requestLogProperties) {
        this.requestLogRepository = requestLogRepository;
        this.requestLogProperties = requestLogProperties;
    }

    @Scheduled(fixedRateString = "${mockx.request-log.cleanup-interval-ms}")
    public void cleanupExpiredLogs() {
        execute();
    }

    @Override
    protected void doExecute() {
        Instant before = Instant.now().minus(requestLogProperties.getRetentionHours(), ChronoUnit.HOURS);
        int deleted = requestLogRepository.deleteOlderThan(before);
        if (deleted > 0) {
            log.info("Expired request logs cleaned: deleted {} rows (retention={}h)", deleted,
                    requestLogProperties.getRetentionHours());
        }
    }
}
