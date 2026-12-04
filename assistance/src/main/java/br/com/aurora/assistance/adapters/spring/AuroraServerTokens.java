package br.com.aurora.assistance.adapters.spring;

import io.modelcontextprotocol.modern.client.transport.HttpClientMcpTransport;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.springframework.ai.mcp.customizer.McpClientCustomizer;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.ClientCredentialsOAuth2AuthorizedClientProvider;
import org.springframework.security.oauth2.client.InMemoryOAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.endpoint.RestClientClientCredentialsTokenResponseClient;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import reactor.core.publisher.Mono;

/**
 * The assistant as a client of OAuth 2.1 (lesson 13-10): one token for each server of the Aurora, by client_credentials,
 * with the scopes of its work there and the address of the server as the resource (RFC 8707), so that the token opens
 * that server and no other. Spring Security keeps each token and asks for a new one when it expires. A connection with
 * no scopes here, a partner, gets no token: a token of the Aurora in the hands of another company is a key it could use
 * on the servers of the Aurora.
 */
public final class AuroraServerTokens implements McpClientCustomizer<HttpClientMcpTransport.Builder> {

    private static final String CLIENT = "aurora-assistance";

    private final Map<String, String> scopes;
    private final AuthorizedClientServiceOAuth2AuthorizedClientManager tokens;

    /**
     * @param scopes the scopes of each connection of the Aurora, by its name, separated by spaces
     * @param resources the address of each of those servers, as the client reaches it
     */
    public AuroraServerTokens(String issuer, String secret, Map<String, String> scopes, Map<String, String> resources) {
        this.scopes = Map.copyOf(scopes);
        List<ClientRegistration> registrations = scopes.entrySet().stream()
                .map(server -> ClientRegistration.withRegistrationId(server.getKey())
                        .clientId(CLIENT)
                        .clientSecret(secret)
                        .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                        .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                        .scope(server.getValue().split(" "))
                        .tokenUri(issuer + "/oauth2/token")
                        .build())
                .toList();
        // Without the resource, the token is for the client itself, and no server accepts it (P4, lesson 13-06).
        RestClientClientCredentialsTokenResponseClient tokenRequests =
                new RestClientClientCredentialsTokenResponseClient();
        tokenRequests.addParametersConverter(request -> {
            MultiValueMap<String, String> resource = new LinkedMultiValueMap<>();
            resource.add(
                    "resource", resources.get(request.getClientRegistration().getRegistrationId()));
            return resource;
        });
        ClientCredentialsOAuth2AuthorizedClientProvider clientCredentials =
                new ClientCredentialsOAuth2AuthorizedClientProvider();
        clientCredentials.setAccessTokenResponseClient(tokenRequests);
        InMemoryClientRegistrationRepository repository = new InMemoryClientRegistrationRepository(registrations);
        this.tokens = new AuthorizedClientServiceOAuth2AuthorizedClientManager(
                repository, new InMemoryOAuth2AuthorizedClientService(repository));
        this.tokens.setAuthorizedClientProvider(clientCredentials);
    }

    // Called once for each connection, with its name, when the transport is built.
    @Override
    public void customize(String connection, HttpClientMcpTransport.Builder transport) {
        if (!scopes.containsKey(connection)) {
            return;
        }
        // With no token, the server is out of reach, as if it were down: the client leaves its tools out, and the
        // assistant hands off to a person (12-02, D78). The client counts an IOException as out of reach.
        transport.requestCustomizer((request, headers, context) -> Mono.fromCallable(() -> tokenFor(connection))
                .doOnNext(token -> headers.set("Authorization", "Bearer " + token))
                .onErrorMap(failure -> new IOException("No token for " + connection, failure))
                .then());
    }

    private String tokenFor(String connection) {
        OAuth2AuthorizedClient client = tokens.authorize(OAuth2AuthorizeRequest.withClientRegistrationId(connection)
                .principal(CLIENT)
                .build());
        if (client == null) {
            throw new IllegalStateException("No token for " + connection);
        }
        return client.getAccessToken().getTokenValue();
    }
}
