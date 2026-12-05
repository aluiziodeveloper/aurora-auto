package br.com.aurora.assistance.adapters.spring;

import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.modern.client.McpClient;
import io.modelcontextprotocol.modern.client.transport.HttpClientMcpTransport;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.mcp.customizer.McpClientCustomizer;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.ClientCredentialsOAuth2AuthorizedClientProvider;
import org.springframework.security.oauth2.client.DelegatingOAuth2AuthorizedClientProvider;
import org.springframework.security.oauth2.client.InMemoryOAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.TokenExchangeOAuth2AuthorizedClientProvider;
import org.springframework.security.oauth2.client.endpoint.AbstractOAuth2AuthorizationGrantRequest;
import org.springframework.security.oauth2.client.endpoint.RestClientClientCredentialsTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.RestClientTokenExchangeTokenResponseClient;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2Token;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import reactor.core.publisher.Mono;

/**
 * The assistant as a client of OAuth 2.1 (lesson 13-10): one token for each server of the Aurora, by client_credentials,
 * with the scopes of its work there and the address of the server as the resource (RFC 8707), so that the token opens
 * that server and no other. Spring Security keeps each token and asks for a new one when it expires. A connection with
 * no scopes here, a partner, gets no token: a token of the Aurora in the hands of another company is a key it could use
 * on the servers of the Aurora.
 *
 * <p>Lesson 14-10 (T20, the confused deputy of 14-09): in the conversation of a policyholder, the channel puts their
 * token in the security context, and the assistant trades it for one in their name, for that server (RFC 8693), with
 * its own token as the actor: the server reads only their policy, and knows the assistant asked. Their token is never
 * passed on. With no policyholder, the token of the assistant reads nothing that has an owner.
 */
public final class AuroraServerTokens implements McpClientCustomizer<HttpClientMcpTransport.Builder> {

    private static final String CLIENT = "aurora-assistance";

    // The registration that trades the token of the policyholder, for each connection: its name with this prefix.
    private static final String ON_BEHALF = "on-behalf:";

    // Where the transport context keeps the policyholder of the call.
    private static final String POLICYHOLDER = "aurora.policyholder";

    private final Map<String, String> scopes;
    private final AuthorizedClientServiceOAuth2AuthorizedClientManager tokens;

    /**
     * @param scopes the scopes of each connection of the Aurora, by its name, separated by spaces
     * @param resources the address of each of those servers, as the client reaches it
     */
    public AuroraServerTokens(String issuer, String secret, Map<String, String> scopes, Map<String, String> resources) {
        this.scopes = Map.copyOf(scopes);
        List<ClientRegistration> registrations = scopes.entrySet().stream()
                .flatMap(server -> Stream.of(
                                AuthorizationGrantType.CLIENT_CREDENTIALS, AuthorizationGrantType.TOKEN_EXCHANGE)
                        .map(grant -> ClientRegistration.withRegistrationId(
                                        (grant.equals(AuthorizationGrantType.TOKEN_EXCHANGE) ? ON_BEHALF : "")
                                                + server.getKey())
                                .clientId(CLIENT)
                                .clientSecret(secret)
                                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                                .authorizationGrantType(grant)
                                .scope(server.getValue().split(" "))
                                .tokenUri(issuer + "/oauth2/token")
                                .build()))
                .toList();
        // Without the resource, the token is for the client itself, and no server accepts it (P4, lesson 13-06).
        RestClientClientCredentialsTokenResponseClient tokenRequests =
                new RestClientClientCredentialsTokenResponseClient();
        tokenRequests.addParametersConverter(request -> resource(request, resources));
        ClientCredentialsOAuth2AuthorizedClientProvider clientCredentials =
                new ClientCredentialsOAuth2AuthorizedClientProvider();
        clientCredentials.setAccessTokenResponseClient(tokenRequests);
        RestClientTokenExchangeTokenResponseClient exchangeRequests = new RestClientTokenExchangeTokenResponseClient();
        exchangeRequests.addParametersConverter(request -> resource(request, resources));
        TokenExchangeOAuth2AuthorizedClientProvider tokenExchange = new TokenExchangeOAuth2AuthorizedClientProvider();
        tokenExchange.setAccessTokenResponseClient(exchangeRequests);
        // The actor: the token of the assistant for the same server. The subject is the principal of the request.
        tokenExchange.setActorTokenResolver(context -> ownToken(
                        context.getClientRegistration().getRegistrationId().substring(ON_BEHALF.length()))
                .getAccessToken());
        InMemoryClientRegistrationRepository repository = new InMemoryClientRegistrationRepository(registrations);
        this.tokens = new AuthorizedClientServiceOAuth2AuthorizedClientManager(
                repository, new InMemoryOAuth2AuthorizedClientService(repository));
        this.tokens.setAuthorizedClientProvider(
                new DelegatingOAuth2AuthorizedClientProvider(clientCredentials, tokenExchange));
    }

    /**
     * The policyholder of the call, taken on the thread that calls the tool, where the channel put them, and kept in
     * the transport context for the request: a policyholder is an authentication that carries their token.
     */
    public McpClientCustomizer<McpClient.SyncBuilder> policyholderOfTheCall() {
        return (connection, client) -> client.transportContextProvider(() -> {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            return authentication != null && authentication.getPrincipal() instanceof OAuth2Token
                    ? McpTransportContext.create(Map.of(POLICYHOLDER, authentication))
                    : McpTransportContext.EMPTY;
        });
    }

    // Called once for each connection, with its name, when the transport is built.
    @Override
    public void customize(String connection, HttpClientMcpTransport.Builder transport) {
        if (!scopes.containsKey(connection)) {
            return;
        }
        // With no token, the server is out of reach, as if it were down: the client leaves its tools out, and the
        // assistant hands off to a person (12-02, D78). The client counts an IOException as out of reach.
        transport.requestCustomizer((request, headers, context) -> Mono.fromCallable(
                        () -> tokenFor(connection, (Authentication) context.get(POLICYHOLDER)))
                .doOnNext(token -> headers.set("Authorization", "Bearer " + token))
                .onErrorMap(failure -> new IOException("No token for " + connection, failure))
                .then());
    }

    private String tokenFor(String connection, @Nullable Authentication policyholder) {
        OAuth2AuthorizedClient client = policyholder == null
                ? ownToken(connection)
                : tokens.authorize(OAuth2AuthorizeRequest.withClientRegistrationId(ON_BEHALF + connection)
                        .principal(policyholder)
                        .build());
        if (client == null) {
            throw new IllegalStateException("No token for " + connection);
        }
        return client.getAccessToken().getTokenValue();
    }

    private OAuth2AuthorizedClient ownToken(String connection) {
        OAuth2AuthorizedClient client = tokens.authorize(OAuth2AuthorizeRequest.withClientRegistrationId(connection)
                .principal(CLIENT)
                .build());
        if (client == null) {
            throw new IllegalStateException("No token for " + connection);
        }
        return client;
    }

    private static MultiValueMap<String, String> resource(
            AbstractOAuth2AuthorizationGrantRequest request, Map<String, String> resources) {
        String registration = request.getClientRegistration().getRegistrationId();
        MultiValueMap<String, String> resource = new LinkedMultiValueMap<>();
        resource.add("resource", resources.get(registration.replaceFirst("^" + ON_BEHALF, "")));
        return resource;
    }
}
