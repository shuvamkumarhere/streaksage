package com.streaksage.security.oauth;

import com.streaksage.entity.User;
import com.streaksage.entity.UserIdentity;
import com.streaksage.repository.UserIdentityRepository;
import com.streaksage.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class OAuthAccountServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final UserIdentityRepository identities = mock(UserIdentityRepository.class);
    private final OAuthAccountService service = new OAuthAccountService(users, identities, Clock.systemUTC());

    @BeforeEach
    void setUp() {
        when(identities.findByProviderAndProviderUserId(anyString(), anyString())).thenReturn(Optional.empty());
        when(users.findByEmailIgnoreCase(anyString())).thenReturn(Optional.empty());
        when(users.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(99L);
            return u;
        });
    }

    @Test
    void knownIdentityLogsIntoLinkedUser() {
        UserIdentity id = new UserIdentity();
        id.setUserId(5L);
        User existing = new User();
        existing.setId(5L);
        when(identities.findByProviderAndProviderUserId("github", "123")).thenReturn(Optional.of(id));
        when(users.findById(5L)).thenReturn(Optional.of(existing));

        assertThat(service.resolve(new ExternalProfile("github", "123", null, false, "octo"), "UTC")).isSameAs(existing);
        verify(users, never()).save(any());
    }

    @Test
    void verifiedEmailOfExistingUserIsLinkedNotDuplicated() {
        User existing = new User();
        existing.setId(7L);
        existing.setEmail("asha@example.com");
        when(users.findByEmailIgnoreCase("asha@example.com")).thenReturn(Optional.of(existing));

        User u = service.resolve(new ExternalProfile("google", "g-1", "Asha@Example.com", true, "asha"), "UTC");

        assertThat(u).isSameAs(existing);
        assertThat(u.isEmailVerified()).isTrue();
        ArgumentCaptor<UserIdentity> link = ArgumentCaptor.forClass(UserIdentity.class);
        verify(identities).save(link.capture());
        assertThat(link.getValue().getUserId()).isEqualTo(7L);
        assertThat(link.getValue().getProviderUserId()).isEqualTo("g-1");
        verify(users, never()).save(any());
    }

    @Test
    void unverifiedEmailIsRejected_preventsAccountTakeover() {
        assertThatThrownBy(() -> service.resolve(new ExternalProfile("github", "9", "victim@example.com", false, "x"), "UTC"))
                .isInstanceOf(OAuthAccountException.class);
        verify(identities, never()).save(any());
    }

    @Test
    void newUserCreatedWithoutPasswordAndUniqueUsername() {
        when(users.existsByUsername("Jane.Doe")).thenReturn(true);
        User u = service.resolve(new ExternalProfile("google", "g-2", "jane@example.com", true, "Jane Doe"), "Asia/Kolkata");

        assertThat(u.getUsername()).startsWith("Jane.Doe-");
        assertThat(u.getPasswordHash()).isNull();
        assertThat(u.getTimezone()).isEqualTo("Asia/Kolkata");
        assertThat(u.isEmailVerified()).isTrue();
    }
}
