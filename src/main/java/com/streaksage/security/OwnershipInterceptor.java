package com.streaksage.security;

import com.streaksage.entity.Role;
import com.streaksage.exception.ForbiddenException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.Map;

/**
 * Every route under /api/v1/users/{userId}/... belongs to that user. This single check
 * guarantees one user can never read or modify another user's habits, streaks or stats
 * (admins excepted), without repeating the check in every controller.
 */
@Component
public class OwnershipInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) {
        @SuppressWarnings("unchecked")
        Map<String, String> vars =
                (Map<String, String>) req.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        if (vars == null || !vars.containsKey("userId")) {
            return true;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof AuthUser)) {
            return true; // unauthenticated requests are already rejected by Spring Security
        }
        AuthUser me = (AuthUser) auth.getPrincipal();
        if (me.getRole() != Role.ADMIN && !String.valueOf(me.getId()).equals(vars.get("userId"))) {
            throw new ForbiddenException("You can only access your own data");
        }
        return true;
    }
}
