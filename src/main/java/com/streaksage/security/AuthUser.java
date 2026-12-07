package com.streaksage.security;

import com.streaksage.entity.Role;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.Instant;

/**
 * The authenticated principal, built entirely from JWT claims – so authenticating a
 * request costs no MySQL query.
 */
@Getter
@AllArgsConstructor
public class AuthUser {

    private final Long id;
    private final String username;
    private final Role role;
    /** Token id + expiry, needed to revoke this exact token on logout. */
    private final String tokenId;
    private final Instant tokenExpiresAt;
    private final Instant tokenIssuedAt;
}
