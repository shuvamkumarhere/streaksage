package com.streaksage.security;

import com.streaksage.config.StreakSageProperties;
import com.streaksage.entity.Role;
import com.streaksage.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

/** Issues and validates HS256-signed JWT access tokens. */
@Service
public class JwtService {

    private final SecretKey key;
    private final StreakSageProperties.Jwt cfg;
    private final Clock clock;

    public JwtService(StreakSageProperties props, Clock clock) {
        this.cfg = props.getSecurity().getJwt();
        this.clock = clock;
        byte[] bytes = Decoders.BASE64.decode(cfg.getSecret());
        if (bytes.length < 32) {
            throw new IllegalStateException("streaksage.security.jwt.secret must be >= 256 bits (base64)");
        }
        this.key = Keys.hmacShaKeyFor(bytes);
    }

    @Getter
    @AllArgsConstructor
    public static class IssuedToken {
        private final String token;
        private final Instant expiresAt;
    }

    public IssuedToken issue(User user) {
        Instant now = clock.instant();
        Instant exp = now.plus(cfg.getTtl());
        String token = Jwts.builder()
                .setId(UUID.randomUUID().toString())
                .setIssuer(cfg.getIssuer())
                .setSubject(String.valueOf(user.getId()))
                .claim("username", user.getUsername())
                .claim("role", user.getRole().name())
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(exp))
                .signWith(key, SignatureAlgorithm.HS256)
                .compact();
        return new IssuedToken(token, exp);
    }

    /** @return the principal, or empty if the token is malformed, tampered with or expired. */
    public Optional<AuthUser> parse(String token) {
        try {
            Claims c = Jwts.parserBuilder()
                    .setSigningKey(key)
                    .requireIssuer(cfg.getIssuer())
                    .setClock(() -> Date.from(clock.instant()))
                    .build()
                    .parseClaimsJws(token)
                    .getBody();
            return Optional.of(new AuthUser(
                    Long.valueOf(c.getSubject()),
                    c.get("username", String.class),
                    Role.valueOf(c.get("role", String.class)),
                    c.getId(),
                    c.getExpiration().toInstant(),
                    c.getIssuedAt().toInstant()));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
