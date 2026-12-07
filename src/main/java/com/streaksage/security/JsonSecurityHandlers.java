package com.streaksage.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.streaksage.exception.ApiError;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.Collections;

/** 401 / 403 from the security layer use the same JSON error shape as the rest of the API. */
@Component
@RequiredArgsConstructor
public class JsonSecurityHandlers {

    private final ObjectMapper objectMapper;

    public AuthenticationEntryPoint unauthorized() {
        return (req, res, ex) -> write(req, res, HttpStatus.UNAUTHORIZED, "Authentication required");
    }

    public AccessDeniedHandler forbidden() {
        return (req, res, ex) -> write(req, res, HttpStatus.FORBIDDEN, "Access denied");
    }

    private void write(HttpServletRequest req, HttpServletResponse res, HttpStatus status, String msg)
            throws IOException {
        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(res.getOutputStream(), new ApiError(Instant.now(), status.value(),
                status.getReasonPhrase(), msg, req.getRequestURI(), Collections.<String>emptyList()));
    }
}
