package com.streaksage.security.otp;

import com.streaksage.config.StreakSageProperties;
import com.streaksage.entity.User;
import com.streaksage.exception.UnauthorizedException;
import com.streaksage.mail.MailService;
import com.streaksage.repository.UserRepository;
import com.streaksage.security.Secrets;
import com.streaksage.security.store.ExpiringStore;
import com.streaksage.security.store.RateLimiter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Locale;
import java.util.Optional;

/**
 * Passwordless sign-in with a 6-digit code sent by email.
 * <ul>
 *   <li>only a SHA-256 hash of the code is stored (Redis, 10 min TTL), never the code</li>
 *   <li>max 5 wrong guesses per code, then it is burned (10^6 codes / 5 tries ≈ 1-in-200,000 guess odds)</li>
 *   <li>max 3 codes per address per 10 minutes</li>
 *   <li>same response for known and unknown addresses (no account enumeration)</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OtpService {

    private static final int MAX_REQUESTS = 3;

    private final UserRepository userRepository;
    private final ExpiringStore store;
    private final RateLimiter rateLimiter;
    private final MailService mail;
    private final StreakSageProperties props;

    /** Always "succeeds" from the caller's point of view. */
    public void requestCode(String rawEmail) {
        String email = normalize(rawEmail);
        Duration ttl = props.getMail().getOtpTtl();
        if (!rateLimiter.allow("otp:" + email, MAX_REQUESTS, ttl)) {
            log.info("OTP request rate-limited");
            return;
        }
        Optional<User> user = userRepository.findByEmailIgnoreCase(email);
        if (!user.isPresent()) {
            return;
        }
        String code = Secrets.numericCode(6);
        store.put(codeKey(email), hash(email, code), ttl);
        store.delete(attemptsKey(email)); // a fresh code gets a fresh set of attempts
        mail.sendLoginCode(user.get().getEmail(), user.get().getUsername(), code, ttl.toMinutes());
    }

    /** @return the user if the code is right; otherwise 401 with one generic message. */
    @Transactional
    public User verify(String rawEmail, String code) {
        String email = normalize(rawEmail);
        String expected = store.get(codeKey(email)).orElseThrow(OtpService::invalid);

        long attempts = store.increment(attemptsKey(email), props.getMail().getOtpTtl());
        if (attempts > props.getMail().getOtpMaxAttempts()) {
            store.delete(codeKey(email));
            throw new UnauthorizedException("Too many attempts. Request a new code.");
        }
        if (code == null || !Secrets.constantTimeEquals(expected, hash(email, code.trim()))) {
            throw invalid();
        }
        store.delete(codeKey(email));
        store.delete(attemptsKey(email));

        User user = userRepository.findByEmailIgnoreCase(email).orElseThrow(OtpService::invalid);
        user.setEmailVerified(true); // receiving the code proves the address
        return user;
    }

    private static UnauthorizedException invalid() {
        return new UnauthorizedException("Invalid or expired code");
    }

    private static String hash(String email, String code) {
        return Secrets.sha256(email + ":" + code);
    }

    private static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static String codeKey(String email) {
        return "otp:code:" + Secrets.sha256(email);
    }

    private static String attemptsKey(String email) {
        return "otp:attempts:" + Secrets.sha256(email);
    }
}
