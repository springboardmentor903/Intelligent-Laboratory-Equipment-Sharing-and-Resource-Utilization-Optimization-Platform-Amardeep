package com.labresource.platform.dashboard.service;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

@Service
public class DashboardCacheService {

    private static final long TTL_SECONDS = 120L; // 2 minutes

    private record CacheEntry<T>(T value, Instant expiresAt) {}

    private final Map<String, CacheEntry<?>> cache = new ConcurrentHashMap<>();

    @SuppressWarnings("unchecked")
    public <T> T getOrCompute(String scopeKey, Supplier<T> loader) {
        Instant now = Instant.now();
        CacheEntry<?> existing = cache.get(scopeKey);
        if (existing != null && existing.expiresAt().isAfter(now)) {
            return (T) existing.value();
        }
        T computed = loader.get();
        cache.put(scopeKey, new CacheEntry<>(computed, now.plusSeconds(TTL_SECONDS)));
        return computed;
    }

    public void evictPrefix(String prefix) {
        cache.keySet().removeIf(k -> k.startsWith(prefix));
    }
}
