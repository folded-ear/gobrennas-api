package com.brennaswitzer.cookbook.security.oauth2;

import com.brennaswitzer.cookbook.config.AppProperties;
import com.brennaswitzer.cookbook.config.JwtConfig;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.Payload;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import jakarta.servlet.http.Cookie;
import org.apache.commons.lang3.SerializationUtils;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;

import java.io.ObjectInputStream;
import java.io.Serial;
import java.io.Serializable;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.brennaswitzer.cookbook.security.oauth2.HttpCookieOAuth2AuthorizationRequestRepository.OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class HttpCookieOAuth2AuthorizationRequestRepositoryTest {

    private static final AtomicBoolean DESERIALIZED = new AtomicBoolean();

    private static class Canary implements Serializable {

        @Serial
        private void readObject(ObjectInputStream in) {
            DESERIALIZED.set(true);
        }

    }

    private final AppProperties.Secret current = secret("current", 1);
    private final AppProperties.Secret previous = secret("previous", 2);

    @Test
    void savedRequestLoads() {
        OAuth2AuthorizationRequest original = authorizationRequest();

        OAuth2AuthorizationRequest loaded = load(repo(current),
                                                 save(repo(current), original));

        assertNotNull(loaded);
        assertEquals(original.getState(), loaded.getState());
        assertEquals(original.getAuthorizationRequestUri(),
                     loaded.getAuthorizationRequestUri());
        assertEquals(original.getAttributes(), loaded.getAttributes());
    }

    @Test
    void requestSignedWithRotatedSecretLoads() {
        String value = save(repo(previous), authorizationRequest());

        assertNotNull(load(repo(current, previous), value));
    }

    @Test
    void missingCookieLoadsNothing() {
        assertNull(repo(current)
                           .loadAuthorizationRequest(new MockHttpServletRequest()));
    }

    @Test
    void unknownSecretLoadsNothing() {
        String value = save(repo(previous), authorizationRequest());

        assertNull(load(repo(current), value));
    }

    @Test
    void tamperedPayloadIsNeverDeserialized() {
        DESERIALIZED.set(false);
        String[] parts = save(repo(current), authorizationRequest())
                .split("\\.");
        parts[1] = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(SerializationUtils.serialize(new Canary()));

        assertNull(load(repo(current), String.join(".", parts)));
        assertFalse(DESERIALIZED.get());
    }

    @Test
    void unsignedPayloadIsNeverDeserialized() {
        DESERIALIZED.set(false);
        String value = Base64.getUrlEncoder()
                .encodeToString(SerializationUtils.serialize(new Canary()));

        assertNull(load(repo(current), value));
        assertFalse(DESERIALIZED.get());
    }

    @Test
    void signedButUnreadablePayloadLoadsNothing() throws Exception {
        String value = sign(new JOSEObjectType("oauth2-auth-request"),
                            "not a serialized object".getBytes());

        assertNull(load(repo(current), value));
    }

    @Test
    void otherTokenTypeIsNeverDeserialized() throws Exception {
        DESERIALIZED.set(false);
        String value = sign(JOSEObjectType.JWT,
                            SerializationUtils.serialize(new Canary()));

        assertNull(load(repo(current), value));
        assertFalse(DESERIALIZED.get());
    }

    private String sign(JOSEObjectType type, byte[] payload) throws Exception {
        return new JwtConfig().jwtMinter(jwkSource(current))
                .mint(new JWSHeader.Builder(JWSAlgorithm.HS512)
                              .type(type)
                              .build(),
                      new Payload(payload),
                      null)
                .serialize();
    }

    private static OAuth2AuthorizationRequest authorizationRequest() {
        return OAuth2AuthorizationRequest.authorizationCode()
                .authorizationUri("https://accounts.example.com/auth")
                .clientId("some-client")
                .redirectUri("https://api.example.com/oauth2/callback/google")
                .state("some-state")
                .attributes(a -> a.put("registration_id", "google"))
                .build();
    }

    private static AppProperties.Secret secret(String id, int fill) {
        byte[] bytes = new byte[64];
        Arrays.fill(bytes, (byte) fill);
        return new AppProperties.Secret(
                id,
                Base64.getEncoder().encodeToString(bytes));
    }

    private static JWKSource<SecurityContext> jwkSource(
            AppProperties.Secret... secrets) {
        AppProperties props = new AppProperties();
        props.getAuth().setTokenSecrets(List.of(secrets));
        JwtConfig config = new JwtConfig();
        return config.jwkSource(config.jwkSet(props));
    }

    private static HttpCookieOAuth2AuthorizationRequestRepository repo(
            AppProperties.Secret... secrets) {
        JWKSource<SecurityContext> source = jwkSource(secrets);
        return new HttpCookieOAuth2AuthorizationRequestRepository(
                new JwtConfig().jwtMinter(source),
                source);
    }

    private static String save(
            HttpCookieOAuth2AuthorizationRequestRepository repo,
            OAuth2AuthorizationRequest authorizationRequest) {
        MockHttpServletResponse response = new MockHttpServletResponse();
        repo.saveAuthorizationRequest(authorizationRequest,
                                      new MockHttpServletRequest(),
                                      response);
        Cookie cookie = response.getCookie(
                OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME);
        assertNotNull(cookie);
        return cookie.getValue();
    }

    private static OAuth2AuthorizationRequest load(
            HttpCookieOAuth2AuthorizationRequestRepository repo,
            String value) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME,
                                      value));
        return repo.loadAuthorizationRequest(request);
    }

}
