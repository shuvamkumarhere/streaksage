package com.streaksage.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;

@Data
public class OAuthExchangeRequest {

    @NotBlank
    private String code;
}
