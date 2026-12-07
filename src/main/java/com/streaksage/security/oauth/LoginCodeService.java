package com.streaksage.security.oauth;

import com.streaksage.exception.UnauthorizedException;
import com.streaksage.security.Secrets;
import com.streaksage.security.store.ExpiringStore;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * After an OAuth login the browser is redirected to the UI with a short-lived, single-use
 * code instead of the JWT itself – so the token never appears in URLs, browser history,
 * Referer headers or server logs. The UI swaps the code for a JWT via POST.
 */
@Component
@RequiredArgsConstructor
public class LoginCodeService {

    private static final Duration TTL = Duration.ofSeconds(60);

    private final ExpiringStore store;

    public String issue(Long userId) {
        String code = Secrets.token(32);
        store.put(key(code), String.valueOf(userId), TTL);
        return code;
    }

    public Long redeem(String code) {
        return store.getAndDelete(key(code == null ? "" : code))
                .map(Long::valueOf)
                .orElseThrow(() -> new UnauthorizedException("Login code is invalid or has expired. Please try again."));
    }

    private static String key(String code) {
        return "oauth:login-code:" + Secrets.sha256(code);
    }
}
