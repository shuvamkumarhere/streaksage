package com.streaksage.security.oauth;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.core.user.OAuth2User;

import java.util.Map;

/** Provider-independent view of who logged in. */
@Getter
@RequiredArgsConstructor
public class ExternalProfile {

    private final String provider;
    /** Stable id at the provider ("sub" for OIDC, numeric "id" for GitHub). Never the email. */
    private final String providerUserId;
    private final String email;
    private final boolean emailVerified;
    private final String usernameHint;

    public static ExternalProfile from(String provider, OAuth2User user) {
        Map<String, Object> a = user.getAttributes();
        String id = a.containsKey("sub") ? String.valueOf(a.get("sub")) : String.valueOf(a.get("id"));
        String email = a.get("email") instanceof String ? (String) a.get("email") : null;
        Object verified = a.get("email_verified");
        boolean emailVerified = verified instanceof Boolean ? (Boolean) verified : "true".equals(String.valueOf(verified));
        String hint = firstNonBlank(str(a.get("login")), str(a.get("preferred_username")),
                email != null ? email.substring(0, email.indexOf('@')) : null, str(a.get("name")), provider + "-user");
        return new ExternalProfile(provider, id, email, emailVerified, hint);
    }

    private static String str(Object o) {
        return o instanceof String ? (String) o : null;
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.trim().isEmpty()) {
                return v.trim();
            }
        }
        return null;
    }
}
