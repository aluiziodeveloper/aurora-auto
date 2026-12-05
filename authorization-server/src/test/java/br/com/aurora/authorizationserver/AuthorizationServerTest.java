package br.com.aurora.authorizationserver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The authorization server of the Aurora (lesson 13-05): the four clients of P4, registered beforehand, each with the
 * scopes of its work. What a token says is read from the token itself, a JWT, as an MCP server will read it (13-06).
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "AURORA_AUTH_ISSUER=http://localhost:9000",
            "AURORA_ASSISTANCE_CLIENT_SECRET={noop}assistance-secret",
            "AURORA_SHOP_CLIENT_SECRET={noop}shop-secret",
            "AURORA_ADJUSTER_CLIENT_SECRET={noop}adjuster-secret",
            "AURORA_APP_REDIRECT_URI=http://localhost:8081/callback",
            "AURORA_AUTH_USER=maria",
            "AURORA_AUTH_PASSWORD=maria-password",
            "AURORA_AUTH_POLICY_NUMBER=AUR-2026-000123"
        })
class AuthorizationServerTest {

    static final String POLICY_SERVER = "http://policy-server:8080/mcp";

    // Where the app sends the questions of the policyholder: the channel of the assistance (module 15).
    static final String ASSISTANCE = "http://assistance:8080";

    static final String TOKEN_EXCHANGE = "urn:ietf:params:oauth:grant-type:token-exchange";

    static final String ACCESS_TOKEN = "urn:ietf:params:oauth:token-type:access_token";

    @LocalServerPort
    int port;

    final JsonMapper json = JsonMapper.builder().build();

    @Autowired
    OAuth2TokenCustomizer<JwtEncodingContext> tokens;

    @Test
    void theMetadataTellsWhereToAskForATokenAndHasNoRegistration() {
        JsonNode metadata = json.readTree(http().get()
                .uri("/.well-known/oauth-authorization-server")
                .retrieve()
                .body(String.class));

        assertThat(metadata.path("issuer").asString()).isEqualTo("http://localhost:9000");
        assertThat(metadata.path("token_endpoint").asString()).isEqualTo("http://localhost:9000/oauth2/token");
        assertThat(metadata.has("registration_endpoint")).isFalse();
    }

    @Test
    void theAssistanceGetsATokenForOneServerWithTheScopeItAsks() {
        JsonNode claims =
                claimsOf(token("aurora-assistance", "assistance-secret", "policy.coverage.read", POLICY_SERVER));

        assertThat(claims.path("sub").asString()).isEqualTo("aurora-assistance");
        assertThat(claims.path("aud").asString()).isEqualTo(POLICY_SERVER);
        assertThat(claims.path("scope").toString()).isEqualTo("[\"policy.coverage.read\"]");
    }

    // P4: a client that does not name the server gets a token for itself, which no MCP server accepts (13-06).
    @Test
    void withNoResourceTheTokenIsForTheClientItself() {
        JsonNode claims = claimsOf(token("aurora-assistance", "assistance-secret", "policy.coverage.read", null));

        assertThat(claims.path("aud").asString()).isEqualTo("aurora-assistance");
    }

    @Test
    void theShopCannotAskForAScopeOfAnotherWork() {
        String answer = askForAToken("oficina-centro", "shop-secret", "claim.repair.authorize", POLICY_SERVER);

        assertThat(answer).contains("invalid_scope");
    }

    @Test
    void aWrongSecretGetsNoToken() {
        String answer = askForAToken("oficina-centro", "not-the-secret", "inspection.status.read", POLICY_SERVER);

        assertThat(answer).contains("invalid_client");
    }

    @Test
    void nobodyRegistersAClient() {
        int status = http().post()
                .uri("/oauth2/register")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"client_name\":\"intruso\",\"grant_types\":[\"client_credentials\"]}")
                .exchange((request, response) -> response.getStatusCode().value());

        assertThat(status).isNotEqualTo(201);
    }

    @Test
    void theAppOfTheInsuredMustProveItStartedTheLogin() {
        String location = http().get()
                .uri("/oauth2/authorize?response_type=code&client_id=aurora-app&scope=inspection.status.read"
                        + "&redirect_uri=http://localhost:8081/callback&state=xyz")
                .exchange((request, response) ->
                        String.valueOf(response.getHeaders().getFirst(HttpHeaders.LOCATION)));

        assertThat(location).startsWith("http://localhost:8081/callback?error=invalid_request");
        assertThat(location).contains("code_challenge");
    }

    // As the request-state key of lesson 11-07: with no variable, the placeholder would be the secret.
    @Test
    void withNoSecretTheServerDoesNotStart() {
        SpringApplication application = new SpringApplication(AuthorizationServerApplication.class);
        application.setDefaultProperties(Map.of(
                "server.port", "0",
                "AURORA_AUTH_ISSUER", "http://localhost:9000",
                "AURORA_APP_REDIRECT_URI", "http://localhost:8081/callback",
                "AURORA_AUTH_USER", "maria",
                "AURORA_AUTH_PASSWORD", "maria-password",
                "AURORA_AUTH_POLICY_NUMBER", "AUR-2026-000123"));

        assertThatThrownBy(application::run).hasStackTraceContaining("AURORA_ASSISTANCE_CLIENT_SECRET");
    }

    // Lesson 13-08 (RN03): the token of a person says whose policy it is, and the MCP servers read only that one.
    // The token of a machine carries no policy. The customizer runs after the one of the library, which writes aud.
    @Test
    void theTokenOfThePolicyholderCarriesTheirPolicy() {
        assertThat(claimsOfAToken(AuthorizationGrantType.AUTHORIZATION_CODE, "maria"))
                .containsEntry("policy_number", "AUR-2026-000123");
        assertThat(claimsOfAToken(AuthorizationGrantType.CLIENT_CREDENTIALS, "aurora-assistance"))
                .doesNotContainKey("policy_number");
    }

    // Lesson 14-10 (RFC 8693): the assistance trades the token Maria gave it for one for the policy server, in her
    // name. Her policy, as in the token of the app, and the assistance as the actor (act): delegation, not a disguise.
    @Test
    void theAssistanceTradesThePolicyholderTokenForOneInHerName() {
        String maria = loginAsMaria(ASSISTANCE);
        String own = token("aurora-assistance", "assistance-secret", "policy.coverage.read", POLICY_SERVER);

        String answer = exchange("aurora-assistance", "assistance-secret", maria, own);

        assertThat(answer).contains("access_token");
        JsonNode claims = claimsOf(json.readTree(answer).path("access_token").asString());
        assertThat(claims.path("sub").asString()).isEqualTo("maria");
        assertThat(claims.path("aud").asString()).isEqualTo(POLICY_SERVER);
        assertThat(claims.path("policy_number").asString()).isEqualTo("AUR-2026-000123");
        assertThat(claims.path("act").path("sub").asString()).isEqualTo("aurora-assistance");
        assertThat(claims.path("scope").toString()).isEqualTo("[\"policy.coverage.read\"]");
    }

    // The shop was not given the trade: a token of a policyholder in its hands opens nothing more.
    @Test
    void theShopCannotTradeATokenOfThePolicyholder() {
        String maria = loginAsMaria(ASSISTANCE);
        String own = token("oficina-centro", "shop-secret", "inspection.status.read", POLICY_SERVER);

        assertThat(exchange("oficina-centro", "shop-secret", maria, own)).contains("unauthorized_client");
    }

    private String exchange(String client, String secret, String subject, String actor) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", TOKEN_EXCHANGE);
        form.add("subject_token", subject);
        form.add("subject_token_type", ACCESS_TOKEN);
        form.add("actor_token", actor);
        form.add("actor_token_type", ACCESS_TOKEN);
        form.add("scope", "policy.coverage.read");
        form.add("resource", POLICY_SERVER);
        return http().post()
                .uri("/oauth2/token")
                .headers(headers -> headers.setBasicAuth(client, secret))
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .exchange((request, response) -> new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8));
    }

    // Maria logs in as with the app (lesson 13-08): the code flow with PKCE, the login form, the code for a token.
    private String loginAsMaria(String resource) {
        String verifier = "a-verifier-of-the-app-with-forty-three-characters-or-more";
        String base = "http://localhost:" + port;
        String authorize = base + "/oauth2/authorize?response_type=code&client_id=aurora-app"
                + "&scope=policy.coverage.read&redirect_uri=http://localhost:8081/callback"
                + "&code_challenge=" + challenge(verifier) + "&code_challenge_method=S256&resource=" + resource;
        HttpClient browser = HttpClient.newBuilder()
                .cookieHandler(new CookieManager())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        send(browser, HttpRequest.newBuilder(URI.create(authorize)).build());
        String form = send(
                        browser,
                        HttpRequest.newBuilder(URI.create(base + "/login")).build())
                .body();
        String csrf = form.replaceFirst("(?s).*name=\"_csrf\" type=\"hidden\" value=\"([^\"]+)\".*", "$1");
        send(
                browser,
                HttpRequest.newBuilder(URI.create(base + "/login"))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(
                                encoded(Map.of("username", "maria", "password", "maria-password", "_csrf", csrf))))
                        .build());
        String callback = send(
                        browser, HttpRequest.newBuilder(URI.create(authorize)).build())
                .headers()
                .firstValue("Location")
                .orElseThrow();
        String code = callback.replaceFirst(".*[?&]code=([^&]+).*", "$1");
        String answer = send(
                        browser,
                        HttpRequest.newBuilder(URI.create(base + "/oauth2/token"))
                                .header("Content-Type", "application/x-www-form-urlencoded")
                                .POST(HttpRequest.BodyPublishers.ofString(encoded(Map.of(
                                        "grant_type",
                                        "authorization_code",
                                        "client_id",
                                        "aurora-app",
                                        "code",
                                        code,
                                        "redirect_uri",
                                        "http://localhost:8081/callback",
                                        "code_verifier",
                                        verifier,
                                        "resource",
                                        resource))))
                                .build())
                .body();
        return json.readTree(answer).path("access_token").asString();
    }

    private static HttpResponse<String> send(HttpClient browser, HttpRequest request) {
        try {
            return browser.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static String encoded(Map<String, String> fields) {
        return fields.entrySet().stream()
                .map(field -> field.getKey() + "=" + URLEncoder.encode(field.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
    }

    private static String challenge(String verifier) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private Map<String, Object> claimsOfAToken(AuthorizationGrantType grant, String principal) {
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder().subject(principal);
        tokens.customize(JwtEncodingContext.with(JwsHeader.with(SignatureAlgorithm.RS256), claims)
                .principal(new TestingAuthenticationToken(principal, null))
                .authorizationGrantType(grant)
                .tokenType(OAuth2TokenType.ACCESS_TOKEN)
                .build());
        return claims.build().getClaims();
    }

    private String token(String client, String secret, String scope, @Nullable String resource) {
        String answer = askForAToken(client, secret, scope, resource);
        return json.readTree(answer).path("access_token").asString();
    }

    private String askForAToken(String client, String secret, String scope, @Nullable String resource) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("scope", scope);
        if (resource != null) {
            form.add("resource", resource);
        }
        return http().post()
                .uri("/oauth2/token")
                .headers(headers -> headers.setBasicAuth(client, secret))
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .exchange((request, response) -> new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8));
    }

    // The payload of a JWT is the middle part, in base64url.
    private JsonNode claimsOf(String token) {
        String payload = token.split("\\.")[1];
        return json.readTree(Base64.getUrlDecoder().decode(payload));
    }

    private RestClient http() {
        // The redirects of the authorization server are answers to read, not to follow.
        HttpClient noRedirects = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        return RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .requestFactory(new JdkClientHttpRequestFactory(noRedirects))
                .build();
    }
}
