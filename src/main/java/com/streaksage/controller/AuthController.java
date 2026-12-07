package com.streaksage.controller;

import com.streaksage.dto.*;
import com.streaksage.security.AuthUser;
import com.streaksage.security.UiRedirects;
import com.streaksage.security.oauth.LoginCodeService;
import com.streaksage.security.oauth.OAuthClientConfig.SimpleClientRegistrationRepository;
import com.streaksage.security.otp.OtpService;
import com.streaksage.security.otp.PasswordResetService;
import com.streaksage.service.AuthService;
import com.streaksage.service.UserService;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import javax.validation.Valid;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private static final String SENT_IF_EXISTS =
            "If an account exists for that email, we've sent it a message. Check your inbox.";

    private final AuthService authService;
    private final UserService userService;
    private final OtpService otpService;
    private final PasswordResetService passwordResetService;
    private final LoginCodeService loginCodes;
    private final SimpleClientRegistrationRepository registrations;
    private final UiRedirects uiRedirects;
    private final MeterRegistry meters;

    // ---------- password ----------

    /** Public. Creates the account and logs it in. */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest req) {
        return authService.register(req);
    }

    /** Public. {@code login} may be the username or the email. */
    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest req) {
        return authService.login(req);
    }

    // ---------- forgot / reset password ----------

    /** Public. Always 202 – never reveals whether the email is registered. */
    @PostMapping("/password/forgot")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse forgotPassword(@Valid @RequestBody EmailRequest req,
                                          @RequestHeader(value = HttpHeaders.ORIGIN, required = false) String origin) {
        passwordResetService.requestReset(req.getEmail(), uiRedirects.baseForOrigin(origin));
        return new MessageResponse(SENT_IF_EXISTS);
    }

    /** Public. Single-use token from the email; signs out all other sessions and logs this one in. */
    @PostMapping("/password/reset")
    public AuthResponse resetPassword(@Valid @RequestBody PasswordResetRequest req) {
        AuthResponse res = authService.tokenFor(passwordResetService.reset(req.getToken(), req.getPassword()));
        meters.counter("streaksage.auth", "event", "password_reset").increment();
        return res;
    }

    // ---------- one-time code (passwordless) ----------

    /** Public. Always 202. */
    @PostMapping("/otp/request")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse requestOtp(@Valid @RequestBody EmailRequest req) {
        otpService.requestCode(req.getEmail());
        return new MessageResponse(SENT_IF_EXISTS);
    }

    @PostMapping("/otp/verify")
    public AuthResponse verifyOtp(@Valid @RequestBody OtpVerifyRequest req) {
        AuthResponse res = authService.tokenFor(otpService.verify(req.getEmail(), req.getCode()));
        meters.counter("streaksage.auth", "event", "otp_login").increment();
        return res;
    }

    // ---------- OAuth ----------

    /** Public. The providers configured on this server, for the UI to render buttons. */
    @GetMapping("/providers")
    public List<AuthProviderResponse> providers() {
        String base = ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
        return StreamSupport.stream(registrations.spliterator(), false)
                .map(r -> new AuthProviderResponse(r.getRegistrationId(), r.getClientName(),
                        base + "/oauth2/authorization/" + r.getRegistrationId()))
                .collect(Collectors.toList());
    }

    /** Public. Swap the one-time code from the OAuth redirect for a JWT. */
    @PostMapping("/oauth/exchange")
    public AuthResponse exchange(@Valid @RequestBody OAuthExchangeRequest req) {
        return authService.tokenFor(userService.get(loginCodes.redeem(req.getCode())));
    }

    // ---------- session ----------

    /** The currently logged-in user (validates the token, e.g. when the UI reloads). */
    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal AuthUser me) {
        return UserResponse.from(userService.get(me.getId()));
    }

    /** Revokes the presented token (Redis denylist until it would expire). */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@AuthenticationPrincipal AuthUser me) {
        authService.logout(me);
    }
}
