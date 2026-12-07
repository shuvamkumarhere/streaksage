package com.streaksage.service;

import com.streaksage.dto.AuthResponse;
import com.streaksage.dto.LoginRequest;
import com.streaksage.dto.RegisterRequest;
import com.streaksage.dto.UserResponse;
import com.streaksage.entity.User;
import com.streaksage.exception.UnauthorizedException;
import com.streaksage.security.AuthUser;
import com.streaksage.security.JwtService;
import com.streaksage.security.TokenDenylist;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {


    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TokenDenylist denylist;
    private final MeterRegistry meterRegistry;

    /** Real BCrypt hash of a random value – compared against when the user doesn't exist. */
    private String dummyHash;

    @PostConstruct
    void init() {
        dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    public AuthResponse register(RegisterRequest req) {
        User user = userService.register(req);
        meterRegistry.counter("streaksage.auth", "event", "register").increment();
        return tokenFor(user);
    }

    public AuthResponse login(LoginRequest req) {
        Optional<User> found = userService.findByLogin(req.getLogin());
        // Always run BCrypt, even for unknown users, so response time doesn't reveal which usernames exist.
        String hash = found.map(User::getPasswordHash).orElse(null);
        boolean ok = passwordEncoder.matches(req.getPassword(), hash != null ? hash : dummyHash) && hash != null;
        if (!ok) {
            meterRegistry.counter("streaksage.auth", "event", "login_failed").increment();
            throw new UnauthorizedException("Invalid username/email or password");
        }
        meterRegistry.counter("streaksage.auth", "event", "login").increment();
        return tokenFor(found.get());
    }

    public void logout(AuthUser me) {
        denylist.revoke(me.getTokenId(), me.getTokenExpiresAt());
        meterRegistry.counter("streaksage.auth", "event", "logout").increment();
    }

    /** Used by OTP, password reset and OAuth flows once the user is proven. */
    public AuthResponse tokenFor(User user) {
        JwtService.IssuedToken t = jwtService.issue(user);
        return new AuthResponse(t.getToken(), "Bearer", t.getExpiresAt(), UserResponse.from(user));
    }
}
