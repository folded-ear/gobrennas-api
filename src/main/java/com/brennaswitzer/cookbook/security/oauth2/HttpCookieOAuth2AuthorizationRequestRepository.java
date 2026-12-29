package com.brennaswitzer.cookbook.security.oauth2;

import com.brennaswitzer.cookbook.util.CookieUtils;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.Payload;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.mint.JWSMinter;
import com.nimbusds.jose.proc.BadJOSEException;
import com.nimbusds.jose.proc.DefaultJOSEObjectTypeVerifier;
import com.nimbusds.jose.proc.DefaultJOSEProcessor;
import com.nimbusds.jose.proc.JOSEProcessor;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.oauth2.sdk.util.StringUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.SerializationException;
import org.apache.commons.lang3.SerializationUtils;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.stereotype.Component;

import java.text.ParseException;

@Component
@Slf4j
public class HttpCookieOAuth2AuthorizationRequestRepository implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {
    public static final String OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME = "oauth2_auth_request";
    public static final String REDIRECT_URI_PARAM_COOKIE_NAME = "redirect_uri";
    private static final int cookieExpireSeconds = 180;
    private static final JWSAlgorithm COOKIE_ALGORITHM = JWSAlgorithm.HS512;
    /**
     * I keep other tokens signed with the same secrets from being accepted.
     */
    private static final JOSEObjectType COOKIE_TYPE = new JOSEObjectType(
            "oauth2-auth-request");

    private final JWSMinter<SecurityContext> minter;
    private final JOSEProcessor<SecurityContext> verifier;

    public HttpCookieOAuth2AuthorizationRequestRepository(
            JWSMinter<SecurityContext> minter,
            JWKSource<SecurityContext> jwkSource) {
        this.minter = minter;
        DefaultJOSEProcessor<SecurityContext> verifier = new DefaultJOSEProcessor<>();
        verifier.setJWSTypeVerifier(
                new DefaultJOSEObjectTypeVerifier<>(COOKIE_TYPE));
        verifier.setJWSKeySelector(
                new JWSVerificationKeySelector<>(COOKIE_ALGORITHM, jwkSource));
        this.verifier = verifier;
    }

    @Override
    public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
        return CookieUtils.getCookie(request, OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME)
                .map(cookie -> verifyAndDeserialize(cookie.getValue()))
                .orElse(null);
    }

    @Override
    public void saveAuthorizationRequest(OAuth2AuthorizationRequest authorizationRequest, HttpServletRequest request, HttpServletResponse response) {
        if (authorizationRequest == null) {
            CookieUtils.deleteCookie(request, response, OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME);
            CookieUtils.deleteCookie(request, response, REDIRECT_URI_PARAM_COOKIE_NAME);
            return;
        }

        CookieUtils.addCookie(response, OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME, serializeAndSign(authorizationRequest), cookieExpireSeconds);
        String redirectUriAfterLogin = request.getParameter(REDIRECT_URI_PARAM_COOKIE_NAME);
        if (StringUtils.isNotBlank(redirectUriAfterLogin)) {
            CookieUtils.addCookie(response, REDIRECT_URI_PARAM_COOKIE_NAME, redirectUriAfterLogin, cookieExpireSeconds);
        }
    }

    @Override
    public OAuth2AuthorizationRequest removeAuthorizationRequest(HttpServletRequest request,
                                                                 HttpServletResponse response) {
        return this.loadAuthorizationRequest(request);
    }

    public void removeAuthorizationRequestCookies(HttpServletRequest request, HttpServletResponse response) {
        CookieUtils.deleteCookie(request, response, OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME);
        CookieUtils.deleteCookie(request, response, REDIRECT_URI_PARAM_COOKIE_NAME);
    }

    @SneakyThrows
    private String serializeAndSign(OAuth2AuthorizationRequest authorizationRequest) {
        return minter.mint(new JWSHeader.Builder(COOKIE_ALGORITHM)
                                   .type(COOKIE_TYPE)
                                   .build(),
                           new Payload(SerializationUtils.serialize(authorizationRequest)),
                           null)
                .serialize();
    }

    /**
     * I return null unless the value was signed by {@link #serializeAndSign},
     * and by a version of the app whose serialized form is still readable.
     * Deserializing untrusted bytes can execute arbitrary code, so the
     * signature must be verified first.
     */
    private OAuth2AuthorizationRequest verifyAndDeserialize(String value) {
        try {
            Payload payload = verifier.process(value, null);
            return SerializationUtils.deserialize(payload.toBytes());
        } catch (ParseException | BadJOSEException | JOSEException | SerializationException e) {
            log.warn("Ignoring invalid authorization request cookie: {}",
                     e.getMessage());
            return null;
        }
    }

}
