package com.streaksage.security.oauth;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.stereotype.Component;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * We only use the provider to *identify* the user, never to call its APIs later, so its access
 * token is not kept (the default would hold it in memory per user – a slow leak and a liability).
 */
@Component
public class NoOpAuthorizedClientRepository implements OAuth2AuthorizedClientRepository {

    @Override
    public <T extends OAuth2AuthorizedClient> T loadAuthorizedClient(String id, Authentication p, HttpServletRequest r) {
        return null;
    }

    @Override
    public void saveAuthorizedClient(OAuth2AuthorizedClient c, Authentication p, HttpServletRequest r, HttpServletResponse s) {
        // intentionally not stored
    }

    @Override
    public void removeAuthorizedClient(String id, Authentication p, HttpServletRequest r, HttpServletResponse s) {
        // nothing stored
    }
}
