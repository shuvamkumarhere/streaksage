package com.streaksage.security.store;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class RedisExpiringStore implements ExpiringStore {

    private static final String PREFIX = "streaksage:auth:";

    private final StringRedisTemplate redis;

    @Override
    public void put(String key, String value, Duration ttl) {
        redis.opsForValue().set(PREFIX + key, value, ttl);
    }

    @Override
    public Optional<String> get(String key) {
        return Optional.ofNullable(redis.opsForValue().get(PREFIX + key));
    }

    @Override
    public Optional<String> getAndDelete(String key) {
        return Optional.ofNullable(redis.opsForValue().getAndDelete(PREFIX + key)); // Redis GETDEL
    }

    @Override
    public void delete(String key) {
        redis.delete(PREFIX + key);
    }

    @Override
    public long increment(String key, Duration window) {
        Long n = redis.opsForValue().increment(PREFIX + key);
        if (n != null && n == 1L) {
            redis.expire(PREFIX + key, window);
        }
        return n == null ? 0 : n;
    }
}
