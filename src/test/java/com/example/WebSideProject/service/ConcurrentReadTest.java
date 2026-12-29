package com.example.WebSideProject.service;

import org.junit.jupiter.api.Test;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import static org.assertj.core.api.Assertions.assertThat;

class ConcurrentReadTest {
    @Test
    void oneMissingNationalReadCanBeSharedAndExplicitlyRetried() throws Exception {
        var reads = new ConcurrentRead<String, String>();
        var calls = new AtomicInteger();
        var first = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var waiter = new AtomicReference<Thread>();
        var pool = Executors.newFixedThreadPool(2);
        try {
            var a = pool.submit(() -> reads.share("today", () -> {
                calls.incrementAndGet();
                first.countDown();
                try {
                    if (!release.await(10, TimeUnit.SECONDS)) throw new AssertionError("no release");
                } catch (InterruptedException e) { throw new AssertionError(e); }
                return null;
            }));
            assertThat(first.await(5, TimeUnit.SECONDS)).isTrue();
            var b = pool.submit(() -> {
                waiter.set(Thread.currentThread());
                return reads.share("today", () -> {
                    calls.incrementAndGet();
                    return "second call";
                });
            });
            org.awaitility.Awaitility.await().atMost(5, TimeUnit.SECONDS)
                    .until(() -> waiter.get() != null && waiter.get().getState() == Thread.State.WAITING);
            assertThat(reads.share("tomorrow", () -> "other")).isEqualTo("other");
            release.countDown();
            assertThat(a.get(5, TimeUnit.SECONDS)).isNull();
            assertThat(b.get(5, TimeUnit.SECONDS)).isNull();
            assertThat(calls.get()).isEqualTo(1);
            assertThat(reads.share("today", () -> "recovered")).isEqualTo("recovered");
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }
}
