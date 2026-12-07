package com.streaksage.security;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Logout for stateless JWTs: the token id is stored in Redis until the token would have
 * expired anyway, so the denylist cleans itself up via TTL.
 */
@Component
@RequiredArgsConstructor
public class TokenDenylist {

    private static final String PREFIX = "streaksage:auth:revoked:";

    private final StringRedisTemplate redis;
    private final Clock clock;

    public void revoke(String tokenId, Instant expiresAt) {
        Duration ttl = Duration.between(clock.instant(), expiresAt);
        if (!ttl.isNegative() && !ttl.isZero()) {
            redis.opsForValue().set(PREFIX + tokenId, "1", ttl);
        }
    }

    public boolean isRevoked(String tokenId) {
        Boolean exists = redis.hasKey(PREFIX + tokenId);
        return exists != null && exists;
    }
}
