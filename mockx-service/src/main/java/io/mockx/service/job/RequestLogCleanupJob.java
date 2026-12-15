package io.mockx.service.job;

import io.mockx.service.config.RequestLogProperties;
import io.mockx.service.service.RequestLogService;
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

    private final RequestLogService requestLogService;
    private final RequestLogProperties requestLogProperties;

    public RequestLogCleanupJob(RequestLogService requestLogService, RequestLogProperties requestLogProperties) {
        this.requestLogService = requestLogService;
        this.requestLogProperties = requestLogProperties;
    }

    @Scheduled(fixedRateString = "${mockx.request-log.cleanup-interval-ms}")
    public void cleanupExpiredLogs() {
        execute();
    }

    @Override
    protected void doExecute() {
        Instant before = Instant.now().minus(requestLogProperties.getRetentionHours(), ChronoUnit.HOURS);
        int deleted = requestLogService.cleanupExpired(before);
        if (deleted > 0) {
            log.info("Expired request logs cleaned: deleted {} rows (retention={}h)", deleted,
                    requestLogProperties.getRetentionHours());
        }
    }
}
