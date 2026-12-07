package com.streaksage.security.otp;

import com.streaksage.config.StreakSageProperties;
import com.streaksage.entity.User;
import com.streaksage.exception.BadRequestException;
import com.streaksage.mail.MailService;
import com.streaksage.repository.UserRepository;
import com.streaksage.security.SessionRevoker;
import com.streaksage.security.store.InMemoryExpiringStore;
import com.streaksage.security.store.RateLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PasswordResetServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final MailService mail = mock(MailService.class);
    private final SessionRevoker revoker = mock(SessionRevoker.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private PasswordResetService service;
    private User asha;

    @BeforeEach
    void setUp() {
        InMemoryExpiringStore store = new InMemoryExpiringStore(Clock.fixed(Instant.parse("2026-12-07T10:00:00Z"), ZoneOffset.UTC));
        service = new PasswordResetService(users, store, new RateLimiter(store), mail, encoder, revoker, new StreakSageProperties());
        asha = new User();
        asha.setId(1L);
        asha.setUsername("asha");
        asha.setEmail("asha@example.com");
        when(users.findByEmailIgnoreCase("asha@example.com")).thenReturn(Optional.of(asha));
        when(users.findById(1L)).thenReturn(Optional.of(asha));
    }

    private String requestAndCaptureToken() {
        service.requestReset("asha@example.com", "http://localhost:3001");
        ArgumentCaptor<String> link = ArgumentCaptor.forClass(String.class);
        verify(mail).sendPasswordReset(eq("asha@example.com"), eq("asha"), link.capture(), anyLong());
        assertThat(link.getValue()).startsWith("http://localhost:3001/reset-password?token=");
        return link.getValue().substring(link.getValue().indexOf("token=") + 6);
    }

    @Test
    void resetSetsPasswordRevokesSessionsAndIsSingleUse() {
        String token = requestAndCaptureToken();
        service.reset(token, "brand-new-password");

        assertThat(encoder.matches("brand-new-password", asha.getPasswordHash())).isTrue();
        assertThat(asha.isEmailVerified()).isTrue();
        verify(revoker).revokeAll(1L);
        verify(mail).sendPasswordChanged("asha@example.com", "asha");
        assertThatThrownBy(() -> service.reset(token, "another-password")).isInstanceOf(BadRequestException.class);
    }

    @Test
    void forgedTokenRejected() {
        requestAndCaptureToken();
        assertThatThrownBy(() -> service.reset("forged-token", "brand-new-password")).isInstanceOf(BadRequestException.class);
    }

    @Test
    void unknownEmailSendsNothing() {
        when(users.findByEmailIgnoreCase("nobody@example.com")).thenReturn(Optional.empty());
        service.requestReset("nobody@example.com", "http://localhost:3001");
        verifyNoInteractions(mail);
    }
}
