package com.streaksage.dto;

import lombok.Data;

import javax.validation.constraints.Email;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

@Data
public class RegisterRequest {

    @NotBlank
    @Size(min = 3, max = 50)
    @Pattern(regexp = "^[A-Za-z0-9._-]+$", message = "may only contain letters, digits, '.', '_' and '-'")
    private String username;

    @NotBlank
    @Email
    private String email;

    /** BCrypt only uses the first 72 bytes, hence the upper bound. */
    @NotBlank
    @Size(min = 8, max = 72)
    private String password;

    /** IANA zone id, e.g. "Asia/Kolkata". Defines what "today" means for this user. */
    private String timezone = "UTC";
}
