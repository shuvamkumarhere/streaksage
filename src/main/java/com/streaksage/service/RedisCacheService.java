package com.streaksage.service;

import com.streaksage.model.Streak;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Service
public class RedisCacheService {

    private static final Logger log = LoggerFactory.getLogger(RedisCacheService.class);
    private static final String STREAK_KEY_PREFIX = "streak:";
    private static final Duration CACHE_TTL = Duration.ofHours(1);

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    // Save streak to Redis
    public void cacheStreak(Long habitId, Streak streak) {
        String key = STREAK_KEY_PREFIX + habitId;
        redisTemplate.opsForValue().set(key, streak, CACHE_TTL);
        log.info("Cached streak for habit {}", habitId);
    }

    // Get streak from Redis
    public Streak getCachedStreak(Long habitId) {
        String key = STREAK_KEY_PREFIX + habitId;
        Streak streak = (Streak) redisTemplate.opsForValue().get(key);
        if (streak != null) {
            log.info("Cache HIT for habit {}", habitId);
        } else {
            log.info("Cache MISS for habit {}", habitId);
        }
        return streak;
    }

    // Delete streak from Redis
    public void invalidateStreak(Long habitId) {
        String key = STREAK_KEY_PREFIX + habitId;
        redisTemplate.delete(key);
        log.info("Invalidated cache for habit {}", habitId);
    }
}