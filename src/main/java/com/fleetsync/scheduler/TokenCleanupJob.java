package com.fleetsync.scheduler;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.fleetsync.repository.PasswordResetTokenRepository;
import com.fleetsync.repository.RefreshTokenRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Limpieza diaria de tokens (PRD-01 RN-01-10): refresh tokens expirados o revocados
 * hace más de 30 días y tokens de restablecimiento usados o expirados.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TokenCleanupJob implements ManualJob {

    static final String JOB_NAME = "token-cleanup";
    private static final Duration RETENTION = Duration.ofDays(30);

    private final JobLockService jobLockService;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    @Scheduled(cron = "${fleetsync.jobs.token-cleanup-cron}", zone = "${fleetsync.timezone}")
    public void run() {
        runNow();
    }

    @Override
    public String name() {
        return JOB_NAME;
    }

    @Override
    public boolean runNow() {
        return jobLockService.runWithLock(JOB_NAME, Duration.ofMinutes(10), this::cleanup);
    }

    void cleanup() {
        Instant now = Instant.now(clock);
        transactionTemplate.executeWithoutResult(status -> {
            int refresh = refreshTokenRepository.deleteExpiredOrRevokedBefore(now.minus(RETENTION));
            int reset = passwordResetTokenRepository.deleteUsedOrExpired(now);
            log.info("Limpieza de tokens: {} refresh tokens y {} tokens de restablecimiento eliminados", refresh, reset);
        });
    }
}
