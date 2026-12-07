package com.streaksage.security.otp;

import com.streaksage.config.StreakSageProperties;
import com.streaksage.entity.User;
import com.streaksage.exception.UnauthorizedException;
import com.streaksage.mail.MailService;
import com.streaksage.repository.UserRepository;
import com.streaksage.security.store.InMemoryExpiringStore;
import com.streaksage.security.store.RateLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OtpServiceTest {

    private static final Instant T0 = Instant.parse("2026-12-07T10:00:00Z");

    private final UserRepository users = mock(UserRepository.class);
    private final MailService mail = mock(MailService.class);
    private InMemoryExpiringStore store;
    private OtpService otp;
    private User asha;

    @BeforeEach
    void setUp() {
        store = new InMemoryExpiringStore(Clock.fixed(T0, ZoneOffset.UTC));
        otp = new OtpService(users, store, new RateLimiter(store), mail, new StreakSageProperties());
        asha = new User();
        asha.setId(1L);
        asha.setUsername("asha");
        asha.setEmail("asha@example.com");
        when(users.findByEmailIgnoreCase("asha@example.com")).thenReturn(Optional.of(asha));
        when(users.findByEmailIgnoreCase("nobody@example.com")).thenReturn(Optional.empty());
    }

    private String requestAndCaptureCode() {
        otp.requestCode("  Asha@Example.com ");
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(mail, atLeastOnce()).sendLoginCode(eq("asha@example.com"), eq("asha"), code.capture(), anyLong());
        return code.getValue();
    }

    @Test
    void correctCodeLogsInOnceAndVerifiesEmail() {
        String code = requestAndCaptureCode();
        assertThat(code).matches("\\d{6}");
        assertThat(otp.verify("asha@example.com", code)).isSameAs(asha);
        assertThat(asha.isEmailVerified()).isTrue();
        // single use
        assertThatThrownBy(() -> otp.verify("asha@example.com", code)).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void codeIsNeverStoredInPlaintext() {
        String code = requestAndCaptureCode();
        assertThat(store.get("otp:code:" + com.streaksage.security.Secrets.sha256("asha@example.com")).get())
                .doesNotContain(code);
    }

    @Test
    void wrongCodeRejectedAndCodeBurnedAfterMaxAttempts() {
        String code = requestAndCaptureCode();
        String wrong = code.equals("000000") ? "111111" : "000000";
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> otp.verify("asha@example.com", wrong)).hasMessage("Invalid or expired code");
        }
        assertThatThrownBy(() -> otp.verify("asha@example.com", code)).hasMessageContaining("Too many attempts");
        assertThatThrownBy(() -> otp.verify("asha@example.com", code)).hasMessage("Invalid or expired code");
    }

    @Test
    void expiredCodeRejected() {
        String code = requestAndCaptureCode();
        store.setClock(Clock.fixed(T0.plus(Duration.ofMinutes(11)), ZoneOffset.UTC));
        assertThatThrownBy(() -> otp.verify("asha@example.com", code)).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void unknownEmailSendsNothingAndLooksTheSame() {
        otp.requestCode("nobody@example.com");   // no exception
        verifyNoInteractions(mail);
        assertThatThrownBy(() -> otp.verify("nobody@example.com", "123456")).hasMessage("Invalid or expired code");
    }

    @Test
    void atMostThreeCodesPerWindow() {
        for (int i = 0; i < 5; i++) {
            otp.requestCode("asha@example.com");
        }
        verify(mail, times(3)).sendLoginCode(anyString(), anyString(), anyString(), anyLong());
    }
}
