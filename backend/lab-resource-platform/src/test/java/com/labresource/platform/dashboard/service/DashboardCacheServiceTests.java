package com.labresource.platform.dashboard.service;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class DashboardCacheServiceTests {

    @Test
    void cachesValueWithinTtlByScopeKey() {
        DashboardCacheService cache = new DashboardCacheService();
        AtomicInteger calls = new AtomicInteger(0);

        String v1 = cache.getOrCompute("manager:1:true:null:30", () -> "val-" + calls.incrementAndGet());
        String v2 = cache.getOrCompute("manager:1:true:null:30", () -> "val-" + calls.incrementAndGet());
        String v3 = cache.getOrCompute("manager:2:true:null:30", () -> "val-" + calls.incrementAndGet());

        assertEquals("val-1", v1);
        assertEquals("val-1", v2);
        assertEquals("val-2", v3);
        assertEquals(2, calls.get());
    }
}
