package com.streaksage.security.oauth;

import com.streaksage.security.UiRedirects;
import com.streaksage.security.store.ExpiringStore;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.SerializationUtils;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.ZoneId;
import java.util.Base64;

/**
 * Keeps the in-flight OAuth authorization request (state, PKCE/nonce, redirect) in Redis keyed
 * by the {@code state} parameter, instead of the HTTP session – so the API stays stateless and
 * any instance can finish a login another instance started. Data is server-side only, so it is
 * safe to (de)serialize; nothing comes from a client cookie.
 *
 * <p>Also remembers where the UI wants the user sent afterwards ({@code redirect_uri}, validated
 * against allowed origins) and the browser's timezone for first-time sign-ups ({@code tz}).
 */
@Component
@RequiredArgsConstructor
public class RedisAuthorizationRequestRepository implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {

    public static final String UI_REDIRECT = "streaksage.ui_redirect";
    public static final String TIMEZONE = "streaksage.tz";
    private static final Duration TTL = Duration.ofMinutes(10);

    private final ExpiringStore store;
    private final UiRedirects uiRedirects;

    @Override
    public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
        String state = request.getParameter("state");
        return state == null ? null : store.get(key(state)).map(RedisAuthorizationRequestRepository::decode).orElse(null);
    }

    @Override
    public void saveAuthorizationRequest(OAuth2AuthorizationRequest authRequest, HttpServletRequest request,
                                         HttpServletResponse response) {
        if (authRequest == null) {
            removeAuthorizationRequest(request, response);
            return;
        }
        String ui = uiRedirects.allowedUrl(request.getParameter("redirect_uri"))
                .orElse(uiRedirects.defaultBase() + "/oauth/callback");
        String tz = validZone(request.getParameter("tz"));
        OAuth2AuthorizationRequest withExtras = OAuth2AuthorizationRequest.from(authRequest)
                .attributes(a -> {
                    a.put(UI_REDIRECT, ui);
                    a.put(TIMEZONE, tz);
                })
                .build();
        store.put(key(authRequest.getState()), encode(withExtras), TTL);
    }

    @Override
    public OAuth2AuthorizationRequest removeAuthorizationRequest(HttpServletRequest request, HttpServletResponse response) {
        String state = request.getParameter("state");
        if (state == null) {
            return null;
        }
        OAuth2AuthorizationRequest r = store.getAndDelete(key(state)).map(RedisAuthorizationRequestRepository::decode).orElse(null);
        if (r != null) {
            // hand the extras to the success / failure handler running in this same request
            request.setAttribute(UI_REDIRECT, r.getAttribute(UI_REDIRECT));
            request.setAttribute(TIMEZONE, r.getAttribute(TIMEZONE));
        }
        return r;
    }

    @Override
    @Deprecated
    public OAuth2AuthorizationRequest removeAuthorizationRequest(HttpServletRequest request) {
        return removeAuthorizationRequest(request, null);
    }

    private static String validZone(String tz) {
        try {
            return tz == null || tz.isEmpty() ? "UTC" : ZoneId.of(tz).getId();
        } catch (DateTimeException e) {
            return "UTC";
        }
    }

    private static String key(String state) {
        return "oauth:state:" + state;
    }

    private static String encode(OAuth2AuthorizationRequest r) {
        return Base64.getEncoder().encodeToString(SerializationUtils.serialize(r));
    }

    private static OAuth2AuthorizationRequest decode(String s) {
        return (OAuth2AuthorizationRequest) SerializationUtils.deserialize(Base64.getDecoder().decode(s));
    }
}
