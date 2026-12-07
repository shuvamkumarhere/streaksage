package com.streaksage.security.store;

import java.time.Duration;
import java.util.Optional;

/**
 * Tiny key/value store with expiry, used for short-lived auth artefacts
 * (OTP codes, reset tokens, OAuth state, one-time login codes, rate-limit counters).
 * Backed by Redis in the app; an in-memory implementation is used in unit tests.
 */
public interface ExpiringStore {

    void put(String key, String value, Duration ttl);

    Optional<String> get(String key);

    /** Atomically read and remove – guarantees single use. */
    Optional<String> getAndDelete(String key);

    void delete(String key);

    /** Increment a counter; the TTL starts with the first increment (fixed window). */
    long increment(String key, Duration window);
}
