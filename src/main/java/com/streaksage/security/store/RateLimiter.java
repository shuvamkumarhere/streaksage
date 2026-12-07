package com.streaksage.security.store;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Fixed-window limiter, e.g. "at most 3 OTP emails per address per 10 minutes". */
@Component
@RequiredArgsConstructor
public class RateLimiter {

    private final ExpiringStore store;

    public boolean allow(String bucket, int max, Duration window) {
        return store.increment("ratelimit:" + bucket, window) <= max;
    }
}
