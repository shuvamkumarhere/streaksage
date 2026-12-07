package com.streaksage.controller;

import com.streaksage.dto.UserResponse;
import com.streaksage.dto.UserStatsResponse;
import com.streaksage.service.StatsService;
import com.streaksage.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Accounts are created via /api/v1/auth/register. Every /users/{userId}/** route is
 * restricted to that user by {@link com.streaksage.security.OwnershipInterceptor}.
 */
@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final StatsService statsService;

    @GetMapping("/{userId}")
    public UserResponse get(@PathVariable Long userId) {
        return UserResponse.from(userService.get(userId));
    }

    /** Served from Redis (pre-computed by the analytics consumer). */
    @GetMapping("/{userId}/stats")
    public UserStatsResponse stats(@PathVariable Long userId) {
        return statsService.getStats(userId);
    }
}
