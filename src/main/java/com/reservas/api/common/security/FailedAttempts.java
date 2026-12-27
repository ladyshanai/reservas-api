package com.reservas.api.common.security;

import java.sql.Timestamp;
import java.time.Instant;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Attempts kept in the database, one row per key. Each operation is a single statement that locks its row, so
 * requests at once wait their turn, whichever instance they reached.
 */
@Repository
public class FailedAttempts {

    private final JdbcClient jdbc;

    public FailedAttempts(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Counts one attempt if that key still had fewer than max. The time runs from the first one, and again from the
     * one that reaches max: that is the block. An attempt that is refused changes nothing, so it never makes the
     * block last longer.
     *
     * @return false if it had none left
     */
    boolean addUpTo(int max, String keyHash, Instant now, Instant expiresAt) {
        return jdbc.sql("""
                INSERT INTO failed_attempt AS kept (key_hash, failures, counted_until, expires_at)
                VALUES (:key, 1, :expiresAt, :expiresAt)
                ON CONFLICT (key_hash) DO UPDATE SET
                    failures = CASE WHEN kept.expires_at > :now THEN kept.failures + 1 ELSE 1 END,
                    counted_until = CASE WHEN kept.expires_at > :now THEN kept.counted_until
                                         ELSE EXCLUDED.counted_until END,
                    expires_at = CASE WHEN kept.expires_at > :now AND kept.failures + 1 < :max
                                      THEN kept.expires_at ELSE EXCLUDED.expires_at END
                WHERE kept.expires_at <= :now OR kept.failures < :max
                """)
                .param("key", keyHash).param("expiresAt", Timestamp.from(expiresAt)).param("now", Timestamp.from(now))
                .param("max", max).update() == 1;
    }

    /**
     * Takes one back. If it was the one that reached max, there is no block after all: the time is again the one
     * that ran from the first attempt. The row of the only one expires at once and goes away.
     */
    void subtractOne(String keyHash, Instant now) {
        jdbc.sql("""
                UPDATE failed_attempt SET failures = GREATEST(failures - 1, 1),
                    expires_at = CASE WHEN failures = 1 THEN :now ELSE counted_until END
                WHERE key_hash = :key AND expires_at > :now
                """)
                .param("key", keyHash).param("now", Timestamp.from(now)).update();
        // Apart, so another attempt that came in between keeps its row: by then it has not expired.
        jdbc.sql("DELETE FROM failed_attempt WHERE key_hash = :key AND expires_at <= :now")
                .param("key", keyHash).param("now", Timestamp.from(now)).update();
    }

    void delete(String keyHash) {
        jdbc.sql("DELETE FROM failed_attempt WHERE key_hash = ?").param(keyHash).update();
    }

    /** Up to that many at a time, and never waiting for a row in use. Returns how many it deleted. */
    int deleteExpired(Instant now, int batchSize) {
        return jdbc.sql("""
                DELETE FROM failed_attempt WHERE key_hash IN (
                    SELECT key_hash FROM failed_attempt WHERE expires_at <= :now
                    ORDER BY expires_at LIMIT :batchSize FOR UPDATE SKIP LOCKED)
                """)
                .param("now", Timestamp.from(now)).param("batchSize", batchSize).update();
    }
}
