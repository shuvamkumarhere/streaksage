package com.streaksage.security.oauth;

import com.streaksage.entity.User;
import com.streaksage.security.UiRedirects;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import javax.servlet.http.HttpServletRequest;

/**
 * End of the provider round-trip: resolve/create the local user, then send the browser back to
 * the UI with a one-time code (success) or an error message (failure).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OAuthLoginHandlers {

    private final OAuthAccountService accounts;
    private final LoginCodeService loginCodes;
    private final UiRedirects uiRedirects;
    private final MeterRegistry meters;

    public AuthenticationSuccessHandler success() {
        return (req, res, auth) -> {
            OAuth2AuthenticationToken token = (OAuth2AuthenticationToken) auth;
            String provider = token.getAuthorizedClientRegistrationId();
            String target;
            try {
                ExternalProfile profile = ExternalProfile.from(provider, token.getPrincipal());
                Object tz = req.getAttribute(RedisAuthorizationRequestRepository.TIMEZONE);
                User user = accounts.resolve(profile, tz != null ? tz.toString() : "UTC");
                target = UriComponentsBuilder.fromUriString(uiTarget(req))
                        .queryParam("code", loginCodes.issue(user.getId())).build().toUriString();
                meters.counter("streaksage.auth", "event", "oauth_login", "provider", provider).increment();
            } catch (OAuthAccountException e) {
                target = errorUrl(req, e.getMessage());
                meters.counter("streaksage.auth", "event", "oauth_rejected", "provider", provider).increment();
            }
            res.sendRedirect(target);
        };
    }

    public AuthenticationFailureHandler failure() {
        return (req, res, ex) -> {
            log.info("OAuth login failed: {}", ex.getMessage());
            meters.counter("streaksage.auth", "event", "oauth_failed", "provider", "unknown").increment();
            res.sendRedirect(errorUrl(req, "Sign-in with the provider was cancelled or failed. Please try again."));
        };
    }

    private String uiTarget(HttpServletRequest req) {
        Object ui = req.getAttribute(RedisAuthorizationRequestRepository.UI_REDIRECT);
        return ui != null ? ui.toString() : uiRedirects.defaultBase() + "/oauth/callback";
    }

    private String errorUrl(HttpServletRequest req, String message) {
        return UriComponentsBuilder.fromUriString(uiTarget(req)).queryParam("error", message)
                .encode().build().toUriString();
    }
}
