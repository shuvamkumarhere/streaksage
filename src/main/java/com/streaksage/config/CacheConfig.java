package com.streaksage.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.streaksage.dto.StreakSnapshot;
import com.streaksage.dto.UserStatsResponse;
import org.springframework.boot.autoconfigure.cache.RedisCacheManagerBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;

import java.time.Duration;

/**
 * Two Redis caches, each with its own TTL and a typed JSON serializer:
 * <ul>
 *   <li>{@code streaks}   – key = habitId, value = {@link StreakSnapshot}</li>
 *   <li>{@code userStats} – key = userId,  value = {@link UserStatsResponse}</li>
 * </ul>
 * Entries are written proactively by the Kafka consumers (@CachePut), so API reads
 * almost always hit Redis instead of MySQL.
 */
@Configuration
public class CacheConfig {

    public static final String STREAKS = "streaks";
    public static final String USER_STATS = "userStats";

    @Bean
    public RedisCacheManagerBuilderCustomizer redisCacheCustomizer(StreakSageProperties props) {
        return builder -> builder
                .withCacheConfiguration(STREAKS,
                        cacheConfig(StreakSnapshot.class, props.getCache().getStreakTtl()))
                .withCacheConfiguration(USER_STATS,
                        cacheConfig(UserStatsResponse.class, props.getCache().getStatsTtl()));
    }

    private static <T> RedisCacheConfiguration cacheConfig(Class<T> type, Duration ttl) {
        ObjectMapper mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        Jackson2JsonRedisSerializer<T> serializer = new Jackson2JsonRedisSerializer<>(type);
        serializer.setObjectMapper(mapper);
        return RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(ttl)
                .disableCachingNullValues()
                .prefixCacheNameWith("streaksage:")
                .serializeValuesWith(SerializationPair.fromSerializer(serializer));
    }
}
