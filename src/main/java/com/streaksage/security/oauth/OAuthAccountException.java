package com.streaksage.security.oauth;

/** A login at the provider succeeded but can't be mapped to a StreakSage account. */
public class OAuthAccountException extends RuntimeException {
    public OAuthAccountException(String message) {
        super(message);
    }
}
