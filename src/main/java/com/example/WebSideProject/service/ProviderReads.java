package com.example.WebSideProject.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Independent reads with one deadline per call. Never submit nested jobs to this executor.
 * A slow upstream can still complete a raw cache entry after the caller has moved on.
 * Never use this for writes, subscription requests or mail.
 */
@Slf4j
@Component
final class ProviderReads {
    private final Executor executor;
    private final Duration timeout;

    ProviderReads(@Qualifier("supplementalExecutor") Executor executor,
                  @Value("${app.external-api.supplemental-timeout:3s}") Duration timeout) {
        this.executor = executor;
        this.timeout = timeout;
    }

    <T> CompletableFuture<T> start(String source, Supplier<T> read, T missing) {
        try {
            return CompletableFuture.supplyAsync(read, executor)
                    .orTimeout(timeout.toMillis(), TimeUnit.MILLISECONDS)
                    .exceptionally(failure -> {
                        log.warn("보조 자료 조회 실패 또는 지연: {}", source);
                        return missing;
                    });
        } catch (RejectedExecutionException busy) {
            log.warn("보조 자료 조회 대기열 초과: {}", source);
            return CompletableFuture.completedFuture(missing);
        }
    }
}
