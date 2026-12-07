package com.streaksage.security;

import com.streaksage.config.StreakSageProperties;
import com.streaksage.security.store.ExpiringStore;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;

/**
 * "Log out everywhere": after a password reset every token issued before that moment is
 * rejected. Stored as a per-user "minimum issued-at"; it only needs to live as long as the
 * longest token lifetime.
 */
@Component
@RequiredArgsConstructor
public class SessionRevoker {

    private final ExpiringStore store;
    private final StreakSageProperties props;
    private final Clock clock;

    public void revokeAll(Long userId) {
        store.put(key(userId), String.valueOf(clock.instant().getEpochSecond()),
                props.getSecurity().getJwt().getTtl());
    }

    public boolean isRevoked(AuthUser u) {
        return store.get(key(u.getId()))
                .map(minIat -> u.getTokenIssuedAt().getEpochSecond() < Long.parseLong(minIat))
                .orElse(false);
    }

    private static String key(Long userId) {
        return "min-iat:" + userId;
    }
}
