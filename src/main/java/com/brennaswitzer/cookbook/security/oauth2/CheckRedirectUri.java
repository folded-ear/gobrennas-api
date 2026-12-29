package com.brennaswitzer.cookbook.security.oauth2;

import com.brennaswitzer.cookbook.config.AppProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.net.URI;

/**
 * I decide where a user may be sent after an OAuth2 login attempt.
 */
@Component
class CheckRedirectUri {

    private final AppProperties appProperties;

    @Autowired
    CheckRedirectUri(AppProperties appProperties) {
        this.appProperties = appProperties;
    }

    /**
     * I compare only host and port, so clients can use whatever paths they
     * want.
     */
    boolean isAuthorized(String uri) {
        URI clientRedirectUri;
        try {
            clientRedirectUri = URI.create(uri);
        } catch (IllegalArgumentException e) {
            return false;
        }
        return appProperties.getOauth2()
                .getAuthorizedRedirectUris()
                .stream()
                .map(URI::create)
                .anyMatch(authorized -> authorized.getHost().equalsIgnoreCase(clientRedirectUri.getHost())
                                        && authorized.getPort() == clientRedirectUri.getPort());
    }

}
