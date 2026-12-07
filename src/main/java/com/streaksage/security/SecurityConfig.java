package com.streaksage.security;

import com.streaksage.security.oauth.GithubAwareOAuth2UserService;
import com.streaksage.security.oauth.NoOpAuthorizedClientRepository;
import com.streaksage.security.oauth.OAuthLoginHandlers;
import com.streaksage.security.oauth.RedisAuthorizationRequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtFilter;
    private final JsonSecurityHandlers handlers;
    private final RedisAuthorizationRequestRepository authorizationRequests;
    private final GithubAwareOAuth2UserService oauthUserService;
    private final NoOpAuthorizedClientRepository authorizedClients;
    private final OAuthLoginHandlers oauthHandlers;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // stateless bearer-token API: no session, no CSRF cookie to protect
                .csrf().disable()
                .cors().and()           // uses the MVC CORS config from WebConfig
                .sessionManagement().sessionCreationPolicy(SessionCreationPolicy.STATELESS).and()
                .httpBasic().disable()
                .formLogin().disable()
                .logout().disable()
                .requestCache().disable()
                .exceptionHandling()
                    .authenticationEntryPoint(handlers.unauthorized())   // JSON 401, never a redirect
                    .accessDeniedHandler(handlers.forbidden())
                .and()
                .authorizeRequests()
                    .antMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                    .antMatchers(HttpMethod.GET, "/api/v1/auth/providers").permitAll()
                    .antMatchers(HttpMethod.POST,
                            "/api/v1/auth/register", "/api/v1/auth/login", "/api/v1/auth/oauth/exchange",
                            "/api/v1/auth/otp/request", "/api/v1/auth/otp/verify",
                            "/api/v1/auth/password/forgot", "/api/v1/auth/password/reset").permitAll()
                    // OAuth round-trip: start (/oauth2/authorization/{id}) and provider callback
                    .antMatchers("/oauth2/**", "/login/oauth2/**").permitAll()
                    // health for Docker/K8s probes, prometheus for the scraper (keep it on a private network)
                    .antMatchers("/actuator/health/**", "/actuator/info", "/actuator/prometheus").permitAll()
                    .antMatchers("/actuator/**", "/api/v1/admin/**").hasRole("ADMIN")
                    .anyRequest().authenticated()
                .and()
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

        http.oauth2Login(o -> o
                .authorizationEndpoint(a -> a.authorizationRequestRepository(authorizationRequests))
                .userInfoEndpoint(u -> u.userService(oauthUserService))   // OIDC providers use the default OidcUserService
                .authorizedClientRepository(authorizedClients)
                .successHandler(oauthHandlers.success())
                .failureHandler(oauthHandlers.failure()));
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(10);
    }
}
