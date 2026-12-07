package com.streaksage.security.otp;

import com.streaksage.config.StreakSageProperties;
import com.streaksage.entity.User;
import com.streaksage.exception.BadRequestException;
import com.streaksage.mail.MailService;
import com.streaksage.repository.UserRepository;
import com.streaksage.security.Secrets;
import com.streaksage.security.SessionRevoker;
import com.streaksage.security.store.ExpiringStore;
import com.streaksage.security.store.RateLimiter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Locale;
import java.util.Optional;

/**
 * Forgot password: emails a single-use link containing a 256-bit random token. Only the
 * token's SHA-256 is stored (30 min TTL). Resetting signs the user out everywhere.
 * Also how OAuth/OTP-only accounts set a password for the first time.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordResetService {

    private static final int MAX_REQUESTS = 3;

    private final UserRepository userRepository;
    private final ExpiringStore store;
    private final RateLimiter rateLimiter;
    private final MailService mail;
    private final PasswordEncoder passwordEncoder;
    private final SessionRevoker sessionRevoker;
    private final StreakSageProperties props;

    /** Always "succeeds" from the caller's point of view. */
    public void requestReset(String rawEmail, String uiBaseUrl) {
        String email = rawEmail == null ? "" : rawEmail.trim().toLowerCase(Locale.ROOT);
        Duration ttl = props.getMail().getPasswordResetTtl();
        if (!rateLimiter.allow("pwreset:" + email, MAX_REQUESTS, ttl)) {
            log.info("Password reset request rate-limited");
            return;
        }
        Optional<User> user = userRepository.findByEmailIgnoreCase(email);
        if (!user.isPresent()) {
            return;
        }
        String token = Secrets.token(32);
        store.put(key(token), String.valueOf(user.get().getId()), ttl);
        String link = uiBaseUrl + "/reset-password?token=" + token;
        mail.sendPasswordReset(user.get().getEmail(), user.get().getUsername(), link, ttl.toMinutes());
    }

    @Transactional
    public User reset(String token, String newPassword) {
        String userId = store.getAndDelete(key(token == null ? "" : token))   // single use
                .orElseThrow(() -> new BadRequestException("This reset link is invalid or has expired"));
        User user = userRepository.findById(Long.valueOf(userId))
                .orElseThrow(() -> new BadRequestException("This reset link is invalid or has expired"));
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setEmailVerified(true); // the link was delivered to this address
        sessionRevoker.revokeAll(user.getId());
        mail.sendPasswordChanged(user.getEmail(), user.getUsername());
        return user;
    }

    private static String key(String token) {
        return "pwreset:" + Secrets.sha256(token);
    }
}
