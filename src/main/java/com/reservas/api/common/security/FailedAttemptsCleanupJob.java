package com.reservas.api.common.security;

import java.time.Clock;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Deletes the expired attempts of every company, in short batches so logins never wait for it. They stopped counting
 * by themselves: this only keeps the table small.
 */
@Component
public class FailedAttemptsCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(FailedAttemptsCleanupJob.class);

    private static final int BATCH_SIZE = 1_000;

    private final FailedAttempts attempts;
    private final Clock clock;

    public FailedAttemptsCleanupJob(FailedAttempts attempts, Clock clock) {
        this.attempts = attempts;
        this.clock = clock;
    }

    @Scheduled(cron = "${app.attempt-limits.cleanup-cron}", zone = "${app.time-zone}")
    public void run() {
        Instant now = clock.instant();
        int total = 0;
        int deleted;
        do {
            deleted = attempts.deleteExpired(now, BATCH_SIZE);
            total += deleted;
        } while (deleted == BATCH_SIZE);
        if (total > 0) {
            log.info("Intentos vencidos borrados: {}", total);
        }
    }
}
