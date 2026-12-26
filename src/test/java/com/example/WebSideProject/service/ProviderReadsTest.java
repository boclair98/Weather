package com.example.WebSideProject.service;

import org.junit.jupiter.api.Test;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class ProviderReadsTest {
    @Test
    void independentLookupsRunTogetherAndOnlyTheLateSourceIsMissing() throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var release = new CountDownLatch(1);
        var started = new CountDownLatch(1);
        try {
            var reads = new ProviderReads(pool, Duration.ofSeconds(1));
            var slow = reads.start("uv", () -> {
                started.countDown();
                try { release.await(5,TimeUnit.SECONDS); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                return 6;
            }, -1);
            assertThat(started.await(2,TimeUnit.SECONDS)).isTrue();
            assertThat(reads.start("air", () -> "station", "-").join()).isEqualTo("station");
            assertThat(slow.get(3, TimeUnit.SECONDS)).isEqualTo(-1);
            release.countDown();
            assertThat(slow.join()).isEqualTo(-1);
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void busyWorkerAndProviderErrorReturnMissingWithoutPoisoningTheNextRead() {
        var busy = new ProviderReads(job -> { throw new RejectedExecutionException(); }, Duration.ofSeconds(1));
        assertThat(busy.start("air", () -> 1, -1).join()).isEqualTo(-1);
        var reads = TestProviderReads.direct();
        assertThat(reads.start("air", () -> { throw new IllegalArgumentException(); }, -1).join()).isEqualTo(-1);
        assertThat(reads.start("air", () -> 0, -1).join()).isZero();
    }
}
