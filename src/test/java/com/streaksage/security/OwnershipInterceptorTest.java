package com.streaksage.security;

import com.streaksage.entity.Role;
import com.streaksage.exception.ForbiddenException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerMapping;

import java.time.Instant;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OwnershipInterceptorTest {

    private final OwnershipInterceptor interceptor = new OwnershipInterceptor();

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static void loginAs(long id, Role role) {
        AuthUser u = new AuthUser(id, "u" + id, role, "jti", Instant.now().plusSeconds(60), Instant.now());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(u, null, Collections.emptyList()));
    }

    private static MockHttpServletRequest requestFor(String userId) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, Collections.singletonMap("userId", userId));
        return req;
    }

    @Test
    void ownerIsAllowed() {
        loginAs(7, Role.USER);
        assertThat(interceptor.preHandle(requestFor("7"), new MockHttpServletResponse(), new Object())).isTrue();
    }

    @Test
    void otherUserIsForbidden() {
        loginAs(7, Role.USER);
        assertThatThrownBy(() -> interceptor.preHandle(requestFor("8"), new MockHttpServletResponse(), new Object()))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void adminMayAccessAnyUser() {
        loginAs(1, Role.ADMIN);
        assertThat(interceptor.preHandle(requestFor("8"), new MockHttpServletResponse(), new Object())).isTrue();
    }
}
