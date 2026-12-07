package com.streaksage.security.store;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Test double for {@link ExpiringStore} with a controllable clock. */
public class InMemoryExpiringStore implements ExpiringStore {

    private final Map<String, String> values = new HashMap<>();
    private final Map<String, Instant> expiry = new HashMap<>();
    private Clock clock;

    public InMemoryExpiringStore(Clock clock) {
        this.clock = clock;
    }

    public void setClock(Clock clock) {
        this.clock = clock;
    }

    public int size() {
        values.keySet().removeIf(this::expired);
        return values.size();
    }

    private boolean expired(String k) {
        Instant e = expiry.get(k);
        return e != null && !clock.instant().isBefore(e);
    }

    @Override
    public void put(String key, String value, Duration ttl) {
        values.put(key, value);
        expiry.put(key, clock.instant().plus(ttl));
    }

    @Override
    public Optional<String> get(String key) {
        if (expired(key)) {
            delete(key);
        }
        return Optional.ofNullable(values.get(key));
    }

    @Override
    public Optional<String> getAndDelete(String key) {
        Optional<String> v = get(key);
        delete(key);
        return v;
    }

    @Override
    public void delete(String key) {
        values.remove(key);
        expiry.remove(key);
    }

    @Override
    public long increment(String key, Duration window) {
        long n = get(key).map(Long::parseLong).orElse(0L) + 1;
        if (n == 1) {
            put(key, "1", window);
        } else {
            values.put(key, String.valueOf(n));
        }
        return n;
    }
}
