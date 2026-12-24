package com.snail.platform.framework.event.relay;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class EventCleanupWorkerTest {

    @Test
    void continuesAfterFailedRoundAndStopsCleanly() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        CountDownLatch secondRound = new CountDownLatch(1);
        Runnable cleanup = () -> {
            if (calls.incrementAndGet() == 1) {
                throw new IllegalStateException("storage temporarily unavailable");
            }
            secondRound.countDown();
        };
        EventCleanupWorker worker = new EventCleanupWorker(cleanup, 20, 0);

        worker.start();

        assertThat(worker.isRunning()).isTrue();
        assertThat(secondRound.await(3, TimeUnit.SECONDS)).isTrue();
        worker.stop();
        assertThat(worker.isRunning()).isFalse();
        int callsAfterStop = calls.get();
        Thread.sleep(80);
        assertThat(calls.get()).isEqualTo(callsAfterStop);
    }

    @Test
    void fatalErrorStopsWorkerAndFurtherRounds() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        CountDownLatch firstRound = new CountDownLatch(1);
        EventCleanupWorker worker = new EventCleanupWorker(() -> {
            calls.incrementAndGet();
            firstRound.countDown();
            throw new AssertionError("fatal cleanup failure");
        }, 20, 0);

        worker.start();

        assertThat(firstRound.await(3, TimeUnit.SECONDS)).isTrue();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (worker.isRunning() && System.nanoTime() < deadline) {
            Thread.onSpinWait();
        }
        assertThat(worker.isRunning()).isFalse();
        worker.stop();
        int callsAfterStop = calls.get();
        Thread.sleep(80);
        assertThat(calls.get()).isEqualTo(callsAfterStop);
    }
}
