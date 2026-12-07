package com.streaksage.security.oauth;

import com.streaksage.entity.User;
import com.streaksage.entity.UserIdentity;
import com.streaksage.repository.UserIdentityRepository;
import com.streaksage.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Maps an external login to a local user:
 * <ol>
 *   <li>identity (provider + subject) already linked → that user</li>
 *   <li>else the provider must vouch for the email (verified). Unverified emails are rejected –
 *       linking on an unverified email would let anyone take over an account by registering
 *       its address at a sloppy provider.</li>
 *   <li>a user with that email exists → link the identity to it (same person, new login method)</li>
 *   <li>otherwise → create a new account (no password; can set one via "forgot password")</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OAuthAccountService {

    private final UserRepository userRepository;
    private final UserIdentityRepository identityRepository;
    private final Clock clock;

    @Transactional
    public User resolve(ExternalProfile p, String timezoneForNewUser) {
        Optional<UserIdentity> existing = identityRepository.findByProviderAndProviderUserId(p.getProvider(), p.getProviderUserId());
        if (existing.isPresent()) {
            existing.get().setLastLoginAt(clock.instant());
            return userRepository.findById(existing.get().getUserId())
                    .orElseThrow(() -> new OAuthAccountException("Linked account no longer exists"));
        }

        if (p.getEmail() == null || !p.isEmailVerified()) {
            throw new OAuthAccountException("Your " + p.getProvider() + " account has no verified email address. "
                    + "Verify it there, or sign up with email instead.");
        }

        String email = p.getEmail().trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmailIgnoreCase(email).orElse(null);
        if (user == null) {
            user = new User();
            user.setUsername(uniqueUsername(p.getUsernameHint()));
            user.setEmail(email);
            user.setTimezone(timezoneForNewUser);
            user = userRepository.save(user);
            log.info("Created user {} via {}", user.getId(), p.getProvider());
        } else {
            log.info("Linked {} identity to existing user {}", p.getProvider(), user.getId());
        }
        user.setEmailVerified(true);

        UserIdentity identity = new UserIdentity();
        identity.setUserId(user.getId());
        identity.setProvider(p.getProvider());
        identity.setProviderUserId(p.getProviderUserId());
        identity.setEmail(email);
        identity.setLastLoginAt(clock.instant());
        identityRepository.save(identity);
        return user;
    }

    /** "Jane Doe" -> "Jane.Doe", then "Jane.Doe-4821" if taken. */
    String uniqueUsername(String hint) {
        String base = hint == null ? "" : hint.replaceAll("\\s+", ".").replaceAll("[^A-Za-z0-9._-]", "");
        if (base.length() < 3) {
            base = base + "user";
        }
        if (base.length() > 40) {
            base = base.substring(0, 40);
        }
        String candidate = base;
        for (int i = 0; userRepository.existsByUsername(candidate); i++) {
            if (i > 20) {
                throw new OAuthAccountException("Could not pick a username, please sign up manually");
            }
            candidate = base + "-" + ThreadLocalRandom.current().nextInt(1000, 10000);
        }
        return candidate;
    }
}
