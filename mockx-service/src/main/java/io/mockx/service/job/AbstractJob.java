package io.mockx.service.job;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import io.mockx.service.config.RequestContext;

import java.util.concurrent.atomic.AtomicLong;
import java.util.UUID;


public abstract class AbstractJob {

    private final Logger log = LoggerFactory.getLogger(getClass());
    private final AtomicLong failureCount = new AtomicLong();

    public void execute() {
        String runId = UUID.randomUUID().toString();
        RequestContext.beginTrace(runId);
        try {
            doExecute();
        } catch (RuntimeException e) {
            failureCount.incrementAndGet();
            log.error("Scheduled job {} failed", jobName(), e);
        } finally {
            RequestContext.clear();
        }
    }

    protected abstract void doExecute();

    protected String jobName() {
        return getClass().getSimpleName();
    }

    public long failureCount() {
        return failureCount.get();
    }
}
