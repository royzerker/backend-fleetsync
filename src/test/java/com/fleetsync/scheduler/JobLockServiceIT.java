package com.fleetsync.scheduler;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;

import com.fleetsync.support.AbstractIntegrationTest;

class JobLockServiceIT extends AbstractIntegrationTest {

    @Autowired
    private JobLockService jobLockService;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Test
    void runWithLock_whenFree_runsTaskAndReleasesLock() {
        AtomicInteger executions = new AtomicInteger();

        boolean ran = jobLockService.runWithLock("test-free", Duration.ofMinutes(1), executions::incrementAndGet);

        assertThat(ran).isTrue();
        assertThat(executions).hasValue(1);
        assertThat(redisTemplate.hasKey("fleetsync:lock:job:test-free")).isFalse();
    }

    @Test
    void runWithLock_whenAlreadyLocked_skipsTask() {
        AtomicBoolean innerRan = new AtomicBoolean(false);

        jobLockService.runWithLock("test-busy", Duration.ofMinutes(1), () ->
                innerRan.set(jobLockService.runWithLock("test-busy", Duration.ofMinutes(1), () -> { })));

        assertThat(innerRan).isFalse();
    }

    @Test
    void runWithLock_whenTaskFails_stillReleasesLock() {
        try {
            jobLockService.runWithLock("test-fail", Duration.ofMinutes(1), () -> {
                throw new IllegalStateException("fallo simulado");
            });
        } catch (IllegalStateException expected) {
            // la excepción se propaga al job
        }

        assertThat(redisTemplate.hasKey("fleetsync:lock:job:test-fail")).isFalse();
    }
}
