package com.urlshortener.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class InMemoryRateLimitServiceTest {

    private InMemoryRateLimitService rateLimitService;

    @BeforeEach
    void setUp() {
        rateLimitService = new InMemoryRateLimitService();
    }

    @Test
    void isAllowed_firstRequest_returnsTrue() {
        assertThat(rateLimitService.isAllowed("192.168.1.1")).isTrue();
    }

    @Test
    void isAllowed_underLimit_alwaysReturnsTrue() {
        String ip = "10.0.0.1";
        for (int i = 0; i < 19; i++) {
            assertThat(rateLimitService.isAllowed(ip)).isTrue();
        }
    }

    @Test
    void isAllowed_exceedsLimit_returnsFalse() {
        String ip = "10.0.0.2";
        // Exhaust the limit (20 requests)
        for (int i = 0; i < 20; i++) {
            rateLimitService.isAllowed(ip);
        }
        // 21st request should be rejected
        assertThat(rateLimitService.isAllowed(ip)).isFalse();
    }

    @Test
    void isAllowed_differentKeys_trackedSeparately() {
        String ip1 = "10.0.0.3";
        String ip2 = "10.0.0.4";

        // Exhaust ip1
        for (int i = 0; i < 20; i++) {
            rateLimitService.isAllowed(ip1);
        }

        // ip2 should still be allowed
        assertThat(rateLimitService.isAllowed(ip1)).isFalse();
        assertThat(rateLimitService.isAllowed(ip2)).isTrue();
    }

    @Test
    void isAllowed_atExactLimit_returnsTrue() {
        String ip = "10.0.0.5";
        // 20th request should still be allowed
        for (int i = 0; i < 19; i++) {
            rateLimitService.isAllowed(ip);
        }
        assertThat(rateLimitService.isAllowed(ip)).isTrue();
    }
}
