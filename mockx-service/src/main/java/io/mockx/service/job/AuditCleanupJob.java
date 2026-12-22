package io.mockx.service.job;

import io.mockx.service.service.AuditLogService;
import io.mockx.service.service.SettingsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;


/**
 * 审计保留期日清（UI-DESIGN V1.0 裁决 4）：每日 04:00 按 settings 的 audit.retention_days
 * （缺省 90 天，可热改）清理过期审计行。保留期是 settings 层可热改配置（§2 分层），任务每次
 * 跑时读当前值，改天数无需重启。
 */
@Component
public class AuditCleanupJob extends AbstractJob {

    private static final Logger log = LoggerFactory.getLogger(AuditCleanupJob.class);

    private final AuditLogService auditLogService;
    private final SettingsService settingsService;

    public AuditCleanupJob(AuditLogService auditLogService, SettingsService settingsService) {
        this.auditLogService = auditLogService;
        this.settingsService = settingsService;
    }

    @Scheduled(cron = "0 0 4 * * *")
    public void cleanupExpiredAudits() {
        execute();
    }

    @Override
    protected void doExecute() {
        int days = settingsService.auditRetentionDays();
        Instant cutoff = Instant.now().minus(days, ChronoUnit.DAYS);
        int deleted = auditLogService.cleanupExpired(cutoff);
        if (deleted > 0) {
            log.info("Expired audit logs cleaned: deleted {} rows (retention={}d)", deleted, days);
        }
    }
}
