package com.keshav.ratelimiter;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RateLimitServiceTest {
    @Test void allowsUpToLimitThenBlocks() {
        RateLimitService service = new RateLimitService(3, 60);
        long now = 1_000_000L;
        assertTrue(service.checkAt("user-1", null, null, now).allowed());
        assertTrue(service.checkAt("user-1", null, null, now).allowed());
        RateLimitService.Decision third = service.checkAt("user-1", null, null, now);
        assertTrue(third.allowed()); assertEquals(0, third.remaining());
        RateLimitService.Decision blocked = service.checkAt("user-1", null, null, now);
        assertFalse(blocked.allowed()); assertTrue(blocked.retryAfterMillis() > 0);
    }
    @Test void tokensRefillOverTime() {
        RateLimitService service = new RateLimitService(2, 10);
        long now = 2_000_000L;
        service.checkAt("k", null, null, now); service.checkAt("k", null, null, now);
        assertFalse(service.checkAt("k", null, null, now).allowed());
        assertTrue(service.checkAt("k", null, null, now + 5_000).allowed());
    }
    @Test void keysAreIndependentAndResettable() {
        RateLimitService service = new RateLimitService(1, 60);
        long now = 3_000_000L;
        assertTrue(service.checkAt("a", null, null, now).allowed());
        assertTrue(service.checkAt("b", null, null, now).allowed());
        assertFalse(service.checkAt("a", null, null, now).allowed());
        assertTrue(service.reset("a"));
        assertTrue(service.checkAt("a", null, null, now).allowed());
    }
    @Test void customLimitAndWindowApply() {
        RateLimitService service = new RateLimitService(5, 60);
        long now = 4_000_000L;
        RateLimitService.Decision d = service.checkAt("api", 10, 30L, now);
        assertEquals(10, d.limit()); assertEquals(30, d.windowSeconds()); assertEquals(9, d.remaining());
    }
}
