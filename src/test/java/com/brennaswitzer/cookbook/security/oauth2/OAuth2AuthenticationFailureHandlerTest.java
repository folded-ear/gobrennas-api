package com.brennaswitzer.cookbook.security.oauth2;

import com.brennaswitzer.cookbook.config.AppProperties;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;

import java.util.List;

import static com.brennaswitzer.cookbook.security.oauth2.HttpCookieOAuth2AuthorizationRequestRepository.REDIRECT_URI_PARAM_COOKIE_NAME;
import static org.junit.jupiter.api.Assertions.assertEquals;

@ExtendWith(MockitoExtension.class)
class OAuth2AuthenticationFailureHandlerTest {

    @Mock
    private HttpCookieOAuth2AuthorizationRequestRepository requestRepo;

    @Test
    void authorizedUriGetsTheError() throws Exception {
        assertEquals("https://app.example.com/some/path?error=oops",
                     redirectFor("https://app.example.com/some/path"));
    }

    @Test
    void missingUriGoesToRoot() throws Exception {
        assertEquals("/?error=oops", redirectFor(null));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://evil.example.com/post-oauth2/redirect",
            "https://app.example.com:8443/some/path",
            "https://app.example.com@evil.example.com/",
            "//evil.example.com/",
            "/relative",
            "not a uri" })
    void unauthorizedUriGoesToRoot(String uri) throws Exception {
        assertEquals("/?error=oops", redirectFor(uri));
    }

    private String redirectFor(String redirectUri) throws Exception {
        AppProperties props = new AppProperties();
        props.getOauth2().setAuthorizedRedirectUris(
                List.of("https://app.example.com/post-oauth2/redirect"));
        var handler = new OAuth2AuthenticationFailureHandler(
                requestRepo,
                new CheckRedirectUri(props));
        var request = new MockHttpServletRequest();
        if (redirectUri != null) {
            request.setCookies(new Cookie(REDIRECT_URI_PARAM_COOKIE_NAME,
                                          redirectUri));
        }
        var response = new MockHttpServletResponse();

        handler.onAuthenticationFailure(request,
                                        response,
                                        new BadCredentialsException("oops"));

        return response.getRedirectedUrl();
    }

}
