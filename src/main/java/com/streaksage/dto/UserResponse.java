package com.streaksage.dto;

import com.streaksage.entity.User;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserResponse {

    private Long id;
    private String username;
    private String email;
    private boolean emailVerified;
    /** False for accounts created via OAuth / OTP only – they can set one through "forgot password". */
    private boolean hasPassword;
    private String timezone;
    private String role;
    private Instant createdAt;

    public static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getUsername(), u.getEmail(), u.isEmailVerified(),
                u.getPasswordHash() != null, u.getTimezone(), u.getRole().name(), u.getCreatedAt());
    }
}
