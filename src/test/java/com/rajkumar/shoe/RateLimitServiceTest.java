package com.rajkumar.shoe;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RateLimitServiceTest {
    @Test
    void blocksRequestsAfterTheConfiguredLimit() {
        RateLimitService rateLimits = new RateLimitService();

        assertEquals(0, rateLimits.tryAcquire("login|client-a", 2, Duration.ofMinutes(1)));
        assertEquals(0, rateLimits.tryAcquire("login|client-a", 2, Duration.ofMinutes(1)));
        assertTrue(rateLimits.tryAcquire("login|client-a", 2, Duration.ofMinutes(1)) > 0);
    }

    @Test
    void keepsDifferentRateLimitKeysIndependent() {
        RateLimitService rateLimits = new RateLimitService();

        assertEquals(0, rateLimits.tryAcquire("login|client-a", 1, Duration.ofMinutes(1)));
        assertEquals(0, rateLimits.tryAcquire("login|client-b", 1, Duration.ofMinutes(1)));
    }
}
