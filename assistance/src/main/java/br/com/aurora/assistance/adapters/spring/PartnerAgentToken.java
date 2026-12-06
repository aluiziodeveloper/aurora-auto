package br.com.aurora.assistance.adapters.spring;

import java.util.function.Supplier;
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

/**
 * The token of the Aurora for the agent of a partner (lesson 15-14; D119, item 4), by client_credentials, with the
 * address of the agent as the resource (RFC 8707). An exception to D95, where no partner gets a token: this one opens
 * only that agent, because every server of the Aurora checks that it is in the audience, and the scope is one the
 * servers of the Aurora do not know. Spring Security keeps the token and asks for a new one when it expires.
 */
public final class PartnerAgentToken implements Supplier<String> {

    private static final String CLIENT = "aurora-assistance";

    private final String registration;
    private final AuthorizedClientServiceOAuth2AuthorizedClientManager tokens;

    public PartnerAgentToken(String issuer, String secret, String registration, String scope, String resource) {
        this.registration = registration;
        InMemoryClientRegistrationRepository repository =
                new InMemoryClientRegistrationRepository(ClientRegistration.withRegistrationId(registration)
                        .clientId(CLIENT)
                        .clientSecret(secret)
                        .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                        .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                        .scope(scope)
                        .tokenUri(issuer + "/oauth2/token")
                        .build());
        // Without the resource, the token is for the client itself, and the agent refuses it (lesson 13-06).
        RestClientClientCredentialsTokenResponseClient requests = new RestClientClientCredentialsTokenResponseClient();
        requests.addParametersConverter(request -> {
            MultiValueMap<String, String> parameters = new LinkedMultiValueMap<>();
            parameters.add("resource", resource);
            return parameters;
        });
        ClientCredentialsOAuth2AuthorizedClientProvider provider =
                new ClientCredentialsOAuth2AuthorizedClientProvider();
        provider.setAccessTokenResponseClient(requests);
        this.tokens = new AuthorizedClientServiceOAuth2AuthorizedClientManager(
                repository, new InMemoryOAuth2AuthorizedClientService(repository));
        this.tokens.setAuthorizedClientProvider(provider);
    }

    @Override
    public String get() {
        OAuth2AuthorizedClient client = tokens.authorize(OAuth2AuthorizeRequest.withClientRegistrationId(registration)
                .principal(CLIENT)
                .build());
        if (client == null) {
            throw new IllegalStateException("No token for " + registration);
        }
        return client.getAccessToken().getTokenValue();
    }
}
