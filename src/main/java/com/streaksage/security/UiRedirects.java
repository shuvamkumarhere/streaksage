package com.streaksage.security;

import com.streaksage.config.StreakSageProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.Optional;

/**
 * Decides where the browser may be sent (OAuth result, links in emails). Only origins listed
 * in {@code streaksage.cors.allowed-origins} are accepted – otherwise an attacker could use
 * the OAuth callback as an open redirect and steal the one-time login code.
 */
@Component
@RequiredArgsConstructor
public class UiRedirects {

    private final StreakSageProperties props;

    public String defaultBase() {
        return stripSlash(props.getUi().getBaseUrl());
    }

    /** A full URL (e.g. http://localhost:5173/oauth/callback) if its origin is allowed. */
    public Optional<String> allowedUrl(String url) {
        if (url == null || url.isEmpty()) {
            return Optional.empty();
        }
        try {
            URI u = URI.create(url);
            if (u.getScheme() == null || u.getHost() == null || u.getRawUserInfo() != null) {
                return Optional.empty();
            }
            return isAllowedOrigin(origin(u)) ? Optional.of(url) : Optional.empty();
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /** Base URL for links in emails: the caller's Origin header if allowed, else the configured UI. */
    public String baseForOrigin(String originHeader) {
        return originHeader != null && isAllowedOrigin(stripSlash(originHeader)) ? stripSlash(originHeader) : defaultBase();
    }

    private boolean isAllowedOrigin(String origin) {
        return props.getCors().getAllowedOrigins().stream().map(UiRedirects::stripSlash).anyMatch(origin::equalsIgnoreCase)
                || origin.equalsIgnoreCase(defaultBase());
    }

    private static String origin(URI u) {
        return u.getScheme() + "://" + u.getHost() + (u.getPort() == -1 ? "" : ":" + u.getPort());
    }

    private static String stripSlash(String s) {
        return s.endsWith("/") ? s.substring(0, s.length() - 1) : s;
    }
}
