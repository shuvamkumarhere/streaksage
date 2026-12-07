package com.streaksage.security;

import com.streaksage.config.StreakSageProperties;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class UiRedirectsTest {

    private final UiRedirects redirects;

    UiRedirectsTest() {
        StreakSageProperties p = new StreakSageProperties();
        p.getCors().setAllowedOrigins(Arrays.asList("http://localhost:5173", "https://app.example.com"));
        p.getUi().setBaseUrl("http://localhost:3001");
        redirects = new UiRedirects(p);
    }

    @Test
    void allowsOnlyConfiguredOrigins_noOpenRedirect() {
        assertThat(redirects.allowedUrl("https://app.example.com/oauth/callback")).isPresent();
        assertThat(redirects.allowedUrl("http://localhost:3001/oauth/callback")).isPresent();
        assertThat(redirects.allowedUrl("https://evil.example.net/oauth/callback")).isEmpty();
        assertThat(redirects.allowedUrl("https://app.example.com.evil.net/x")).isEmpty();
        assertThat(redirects.allowedUrl("https://user@app.example.com/x")).isEmpty();
        assertThat(redirects.allowedUrl("javascript:alert(1)")).isEmpty();
        assertThat(redirects.allowedUrl("//evil.net")).isEmpty();
    }

    @Test
    void emailLinkBaseFallsBackToConfiguredUi() {
        assertThat(redirects.baseForOrigin("http://localhost:5173")).isEqualTo("http://localhost:5173");
        assertThat(redirects.baseForOrigin("https://evil.example.net")).isEqualTo("http://localhost:3001");
        assertThat(redirects.baseForOrigin(null)).isEqualTo("http://localhost:3001");
    }
}
