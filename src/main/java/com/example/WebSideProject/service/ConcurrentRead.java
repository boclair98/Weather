package com.example.WebSideProject.service;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Coalesce callers waiting for one bounded provider read, including a null
 * response or failure. Completed failures do not become cache entries.
 */
final class ConcurrentRead<K, V> {
    private final ConcurrentHashMap<K, CompletableFuture<V>> pending = new ConcurrentHashMap<>();

    V share(K key, Supplier<V> read) {
        var mine = new CompletableFuture<V>();
        var started = pending.putIfAbsent(key, mine);
        if (started != null) return started.join();
        try {
            V value = read.get();
            mine.complete(value);
            return value;
        } catch (RuntimeException | Error failure) {
            mine.completeExceptionally(failure);
            throw failure;
        } finally {
            pending.remove(key, mine);
        }
    }
}
