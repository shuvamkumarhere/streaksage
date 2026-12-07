package com.streaksage.security;

import com.streaksage.config.StreakSageProperties;
import com.streaksage.entity.Role;
import com.streaksage.entity.User;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = Base64.getEncoder().encodeToString(new byte[48]);
    private static final Instant T0 = Instant.parse("2026-12-07T10:00:00Z");

    private static JwtService service(String secret, Clock clock) {
        StreakSageProperties props = new StreakSageProperties();
        props.getSecurity().getJwt().setSecret(secret);
        props.getSecurity().getJwt().setTtl(Duration.ofHours(1));
        return new JwtService(props, clock);
    }

    private static User user() {
        User u = new User();
        u.setId(42L);
        u.setUsername("asha");
        u.setRole(Role.USER);
        return u;
    }

    @Test
    void issuedTokenRoundTripsToPrincipal() {
        JwtService jwt = service(SECRET, Clock.fixed(T0, ZoneOffset.UTC));
        JwtService.IssuedToken t = jwt.issue(user());

        AuthUser me = jwt.parse(t.getToken()).orElseThrow(AssertionError::new);
        assertThat(me.getId()).isEqualTo(42L);
        assertThat(me.getUsername()).isEqualTo("asha");
        assertThat(me.getRole()).isEqualTo(Role.USER);
        assertThat(me.getTokenId()).isNotBlank();
        assertThat(me.getTokenExpiresAt()).isEqualTo(T0.plus(Duration.ofHours(1)));
    }

    @Test
    void expiredTokenIsRejected() {
        String token = service(SECRET, Clock.fixed(T0, ZoneOffset.UTC)).issue(user()).getToken();
        JwtService later = service(SECRET, Clock.fixed(T0.plus(Duration.ofHours(2)), ZoneOffset.UTC));
        assertThat(later.parse(token)).isEmpty();
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        String other = Base64.getEncoder().encodeToString(new byte[]{
                1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16,
                17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32});
        String token = service(other, Clock.fixed(T0, ZoneOffset.UTC)).issue(user()).getToken();
        assertThat(service(SECRET, Clock.fixed(T0, ZoneOffset.UTC)).parse(token)).isEmpty();
    }

    @Test
    void tamperedOrGarbageTokenIsRejected() {
        JwtService jwt = service(SECRET, Clock.fixed(T0, ZoneOffset.UTC));
        String token = jwt.issue(user()).getToken();
        String tampered = token.substring(0, token.length() - 4) + "AAAA";
        assertThat(jwt.parse(tampered)).isEmpty();
        assertThat(jwt.parse("not-a-jwt")).isEmpty();
    }

    @Test
    void shortSecretFailsFast() {
        String shortSecret = Base64.getEncoder().encodeToString(new byte[16]);
        assertThatThrownBy(() -> service(shortSecret, Clock.systemUTC())).isInstanceOf(IllegalStateException.class);
    }
}
