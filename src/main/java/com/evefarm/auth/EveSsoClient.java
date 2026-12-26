package com.evefarm.auth;

import com.evefarm.util.Http;
import com.evefarm.util.Json;
import com.evefarm.util.WebService;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

public final class EveSsoClient {

    private static final String AUTHORIZE_URL = "https://login.eveonline.com/v2/oauth/authorize/";
    private static final String TOKEN_URL = "https://login.eveonline.com/v2/oauth/token";
    private static final String REVOKE_URL = "https://login.eveonline.com/v2/oauth/revoke";
    private static final int HTTP_BAD_REQUEST = 400;
    private static final String INVALID_GRANT = "invalid_grant";

    private final WebService sso = new WebService("EVE SSO",
            new Http.Limits(Duration.ofSeconds(15), Duration.ofMinutes(1), 1));

    public URI buildAuthorizeUrl(OAuthConfig config, String state, String codeChallenge, List<String> scopes) {
        String scope = String.join(" ", scopes);
        String query = "response_type=code"
                + "&redirect_uri=" + encode(config.redirectUri())
                + "&client_id=" + encode(config.clientId())
                + "&scope=" + encode(scope)
                + "&code_challenge=" + encode(codeChallenge)
                + "&code_challenge_method=S256"
                + "&state=" + encode(state);
        return URI.create(AUTHORIZE_URL + "?" + query);
    }

    public TokenResponse exchangeAuthorizationCode(OAuthConfig config, String code, String codeVerifier) {
        String body = "grant_type=authorization_code"
                + "&code=" + encode(code)
                + "&client_id=" + encode(config.clientId())
                + "&code_verifier=" + encode(codeVerifier);
        return postToken(body);
    }

    public TokenResponse refreshAccessToken(OAuthConfig config, String refreshToken) {
        String body = "grant_type=refresh_token"
                + "&refresh_token=" + encode(refreshToken)
                + "&client_id=" + encode(config.clientId());
        return postToken(body);
    }

    public void revokeRefreshToken(OAuthConfig config, String refreshToken) {
        send(REVOKE_URL, "token_type_hint=refresh_token"
                + "&token=" + encode(refreshToken)
                + "&client_id=" + encode(config.clientId()));
    }

    private TokenResponse postToken(String form) {
        return Json.read(send(TOKEN_URL, form), TokenResponse.class, "the answer of EVE SSO");
    }

    private String send(String url, String form) {
        HttpResponse<Http.Body> response = sso.ask(Http.request(url)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)));
        String answer = response.body().text();
        if (!Http.isGood(response)) {
            throw failure(response.statusCode(), answer);
        }
        return answer;
    }

    static IllegalStateException failure(int statusCode, String answer) {
        if (statusCode == HTTP_BAD_REQUEST && INVALID_GRANT.equals(Json.errorIn(answer))) {
            return new LoginRejectedException();
        }
        return new IllegalStateException("EVE SSO request failed: HTTP " + statusCode);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
