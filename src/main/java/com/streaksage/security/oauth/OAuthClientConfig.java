package com.streaksage.security.oauth;

import com.streaksage.config.StreakSageProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Registers only the providers that have credentials configured, so the app starts fine with
 * none (Spring Boot's property-based setup would fail on an empty client id).
 * Adding another provider = one more registration here + two env vars.
 */
@Slf4j
@Configuration
public class OAuthClientConfig {

    public static final String REDIRECT_URI = "{baseUrl}/login/oauth2/code/{registrationId}";

    @Bean
    public SimpleClientRegistrationRepository clientRegistrationRepository(StreakSageProperties props) {
        StreakSageProperties.OAuth o = props.getOauth();
        List<ClientRegistration> regs = new ArrayList<>();

        if (o.getGoogle().isConfigured()) {
            regs.add(CommonOAuth2Provider.GOOGLE.getBuilder("google")   // OIDC: openid profile email
                    .clientId(o.getGoogle().getClientId())
                    .clientSecret(o.getGoogle().getClientSecret())
                    .build());
        }
        if (o.getGithub().isConfigured()) {
            regs.add(CommonOAuth2Provider.GITHUB.getBuilder("github")
                    .clientId(o.getGithub().getClientId())
                    .clientSecret(o.getGithub().getClientSecret())
                    .scope("read:user", "user:email")                    // user:email -> verified emails API
                    .build());
        }
        StreakSageProperties.Demo d = o.getDemo();
        if (d.isEnabled()) {
            regs.add(ClientRegistration.withRegistrationId("demo")
                    .clientName("Demo provider")
                    .clientId(d.getClientId() != null ? d.getClientId() : "streaksage")
                    .clientSecret(d.getClientSecret() != null ? d.getClientSecret() : "streaksage-secret")
                    .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                    .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                    .redirectUri(REDIRECT_URI)
                    .scope("openid", "profile", "email")
                    .authorizationUri(d.getBrowserUrl() + "/authorize")    // browser-facing
                    .tokenUri(d.getServerUrl() + "/token")                 // backend-facing
                    .jwkSetUri(d.getServerUrl() + "/jwks")
                    .userInfoUri(d.getServerUrl() + "/userinfo")
                    .issuerUri(d.getServerUrl())                           // ID token "iss" is validated
                    .userNameAttributeName("sub")
                    .build());
        }
        log.info("OAuth providers enabled: {}", regs.isEmpty() ? "none" : regs.stream()
                .map(ClientRegistration::getRegistrationId).reduce((a, b) -> a + ", " + b).orElse(""));
        return new SimpleClientRegistrationRepository(regs);
    }

    /** Like InMemoryClientRegistrationRepository, but allows zero providers and is iterable in order. */
    public static class SimpleClientRegistrationRepository
            implements ClientRegistrationRepository, Iterable<ClientRegistration> {

        private final Map<String, ClientRegistration> byId = new LinkedHashMap<>();

        SimpleClientRegistrationRepository(List<ClientRegistration> regs) {
            regs.forEach(r -> byId.put(r.getRegistrationId(), r));
        }

        @Override
        public ClientRegistration findByRegistrationId(String registrationId) {
            return byId.get(registrationId);
        }

        @Override
        public java.util.Iterator<ClientRegistration> iterator() {
            return Collections.unmodifiableCollection(byId.values()).iterator();
        }
    }
}
