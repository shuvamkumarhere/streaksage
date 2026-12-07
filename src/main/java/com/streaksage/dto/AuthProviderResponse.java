package com.streaksage.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AuthProviderResponse {

    private String id;
    private String name;
    /** Send the browser here (add ?redirect_uri=<ui callback>&tz=<IANA zone>). */
    private String authorizationUrl;
}
