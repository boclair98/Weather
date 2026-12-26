package com.example.WebSideProject.service;

import java.time.Duration;

final class TestProviderReads {
    private TestProviderReads() {}

    static ProviderReads direct() {
        return new ProviderReads(Runnable::run, Duration.ofSeconds(3));
    }
}
