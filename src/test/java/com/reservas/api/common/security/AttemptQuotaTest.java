package com.reservas.api.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.reservas.api.TestcontainersConfiguration;

/** The limit holds in the database, so each quota made here stands for another instance of the backend. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AttemptQuotaTest {

    private static final int MAX = 5;
    private static final Duration BLOCK = Duration.ofMinutes(15);
    private static final Instant START = Instant.parse("2026-12-10T12:00:00Z");

    private final FailedAttempts attempts;
    private final JdbcTemplate jdbc;
    private final String key = UUID.randomUUID().toString();

    AttemptQuotaTest(FailedAttempts attempts, JdbcTemplate jdbc) {
        this.attempts = attempts;
        this.jdbc = jdbc;
    }

    @Test
    void givesExactlyFiveAttemptsPerKey() {
        AttemptQuota quota = instanceAt(START);

        assertThat(IntStream.range(0, 7).mapToObj(i -> quota.take(key)))
                .containsExactly(true, true, true, true, true, false, false);
        assertThat(quota.take(key + "|another")).isTrue();
    }

    @Test
    void severalInstancesAtOnceShareTheSameFive() throws Exception {
        List<Callable<Boolean>> calls = IntStream.range(0, 60)
                .<Callable<Boolean>>mapToObj(i -> () -> instanceAt(START).take(key)).toList();

        List<Boolean> taken;
        try (ExecutorService executor = Executors.newFixedThreadPool(30)) {
            taken = executor.invokeAll(calls).stream().map(Future::resultNow).toList();
        }

        assertThat(taken.stream().filter(Boolean::booleanValue)).hasSize(MAX);
    }

    @Test
    void theBlockEndsFifteenMinutesAfterTheLastAttemptThatCountedNoMatterHowManyWereRefused() {
        IntStream.range(0, MAX).forEach(i -> instanceAt(START).take(key));

        assertThat(instanceAt(START.plus(BLOCK).minusSeconds(1)).take(key)).isFalse();

        AttemptQuota afterwards = instanceAt(START.plus(BLOCK));
        assertThat(IntStream.range(0, 6).mapToObj(i -> afterwards.take(key)))
                .containsExactly(true, true, true, true, true, false);
    }

    @Test
    void whatWasTakenALongTimeAgoIsForgottenEvenIfOthersCameLater() {
        instanceAt(START).take(key);
        IntStream.range(0, 3).forEach(i -> instanceAt(START.plus(BLOCK).minusSeconds(1)).take(key));

        AttemptQuota afterwards = instanceAt(START.plus(BLOCK));
        assertThat(IntStream.range(0, 6).mapToObj(i -> afterwards.take(key)))
                .containsExactly(true, true, true, true, true, false);
    }

    @Test
    void givingOneBackReturnsOnlyThatOne() {
        AttemptQuota quota = instanceAt(START);
        IntStream.range(0, MAX).forEach(i -> quota.take(key));

        quota.giveBack(key);

        assertThat(quota.take(key)).isTrue();
        assertThat(quota.take(key)).isFalse();
    }

    @Test
    void givingBackAtOnceLeavesTheCountRight() throws Exception {
        instanceAt(START).take(key);
        List<Callable<Boolean>> calls = IntStream.range(0, 60).<Callable<Boolean>>mapToObj(i -> () -> {
            boolean isTaken = instanceAt(START).take(key);
            if (isTaken) {
                instanceAt(START).giveBack(key);
            }
            return isTaken;
        }).toList();

        try (ExecutorService executor = Executors.newFixedThreadPool(20)) {
            executor.invokeAll(calls).forEach(Future::resultNow);
        }

        assertThat(IntStream.range(0, 5).mapToObj(i -> instanceAt(START).take(key)))
                .containsExactly(true, true, true, true, false);
    }

    @Test
    void theOnlyOneGivenBackLeavesNone() {
        AttemptQuota quota = instanceAt(START);
        quota.take(key);
        quota.giveBack(key);

        assertThat(IntStream.range(0, 6).mapToObj(i -> quota.take(key)))
                .containsExactly(true, true, true, true, true, false);
    }

    @Test
    void theOnlyOneGivenBackLeavesNoRow() {
        AttemptQuota quota = instanceAt(START);
        quota.take(key);
        quota.giveBack(key);

        assertThat(rowsOf(key)).isZero();
    }

    @Test
    void givingBackTheLastOneDoesNotMakeTheOthersLastLonger() {
        IntStream.range(0, MAX - 1).forEach(i -> instanceAt(START).take(key));
        AttemptQuota later = instanceAt(START.plus(BLOCK).minusSeconds(60));
        later.take(key);
        later.giveBack(key);

        AttemptQuota afterwards = instanceAt(START.plus(BLOCK));
        assertThat(IntStream.range(0, 6).mapToObj(i -> afterwards.take(key)))
                .containsExactly(true, true, true, true, true, false);
    }

    @Test
    void theCleanupDeletesWhatExpiredInAsManyBatchesAsNeeded() {
        jdbc.update("""
                INSERT INTO failed_attempt (key_hash, failures, counted_until, expires_at)
                SELECT 'old-' || n, 1, ?::timestamptz, ?::timestamptz FROM generate_series(1, 2500) n
                """, START.toString(), START.toString());
        instanceAt(START.plusSeconds(60)).take(key);

        new FailedAttemptsCleanupJob(attempts, Clock.fixed(START, ZoneOffset.UTC)).run();

        assertThat(jdbc.queryForObject("SELECT count(*) FROM failed_attempt WHERE key_hash LIKE 'old-%'",
                Integer.class)).isZero();
        assertThat(rowsOf(key)).isOne();
    }

    @Test
    void aResetForgetsThemAll() {
        AttemptQuota quota = instanceAt(START);
        IntStream.range(0, MAX).forEach(i -> quota.take(key));

        quota.reset(key);

        assertThat(quota.take(key)).isTrue();
    }

    private int rowsOf(String attemptKey) {
        return jdbc.queryForObject("SELECT count(*) FROM failed_attempt WHERE key_hash = ?", Integer.class,
                Sha256.of("test|" + attemptKey));
    }

    private AttemptQuota instanceAt(Instant now) {
        return new AttemptQuota(attempts, Clock.fixed(now, ZoneOffset.UTC), "test", MAX, BLOCK);
    }
}
