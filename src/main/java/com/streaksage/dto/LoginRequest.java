package com.streaksage.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;

@Data
public class LoginRequest {

    /** Username or email. */
    @NotBlank
    private String login;

    @NotBlank
    private String password;
}
