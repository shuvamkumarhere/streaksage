package com.streaksage.security.oauth;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * For non-OIDC providers (GitHub). GitHub's /user often has no email (private) and never says
 * whether it is verified, so we ask /user/emails for the primary *verified* address.
 */
@Component
public class GithubAwareOAuth2UserService implements OAuth2UserService<OAuth2UserRequest, OAuth2User> {

    private final DefaultOAuth2UserService delegate = new DefaultOAuth2UserService();
    private final RestTemplate rest = new RestTemplate();

    @Override
    public OAuth2User loadUser(OAuth2UserRequest req) {
        OAuth2User user = delegate.loadUser(req);
        if (!"github".equals(req.getClientRegistration().getRegistrationId())) {
            return user;
        }
        Map<String, Object> attrs = new HashMap<>(user.getAttributes());
        attrs.put("email", null);
        attrs.put("email_verified", false);
        for (Map<String, Object> e : fetchEmails(req.getAccessToken().getTokenValue())) {
            if (Boolean.TRUE.equals(e.get("primary")) && Boolean.TRUE.equals(e.get("verified"))) {
                attrs.put("email", e.get("email"));
                attrs.put("email_verified", true);
            }
        }
        return new DefaultOAuth2User(user.getAuthorities(), attrs, "id");
    }

    private List<Map<String, Object>> fetchEmails(String token) {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token);
        h.set(HttpHeaders.ACCEPT, "application/vnd.github+json");
        try {
            List<Map<String, Object>> body = rest.exchange("https://api.github.com/user/emails", HttpMethod.GET,
                    new HttpEntity<Void>(h), new ParameterizedTypeReference<List<Map<String, Object>>>() { }).getBody();
            return body != null ? body : Collections.<Map<String, Object>>emptyList();
        } catch (RestClientException e) {
            return Collections.emptyList();
        }
    }
}
