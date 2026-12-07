package br.com.aurora.authorizationserver;

import java.util.List;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2TokenExchangeAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2TokenExchangeCompositeAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;

/** The authorization server of the Aurora: it says who calls a server, and what for (lesson 13-05). */
@SpringBootApplication
public class AuthorizationServerApplication {

    // RN03 (lesson 13-08): the token of a person says whose policy it is, and the MCP servers read only that one. One
    // user, from the environment, until there is a directory of the policyholders; the tokens of the machines carry no
    // policy. The library runs this after the customizer that writes aud from the resource.
    // Lesson 14-10: a token traded in the name of the person (RFC 8693) carries the policy of the person too, and the
    // library leaves its aud on the client: the server the assistance named as the resource goes in its place.
    @Bean
    OAuth2TokenCustomizer<JwtEncodingContext> policyOfThePolicyholder(Environment environment) {
        String user = environment.getRequiredProperty("AURORA_AUTH_USER");
        String policyNumber = environment.getRequiredProperty("AURORA_AUTH_POLICY_NUMBER");
        return context -> {
            if (!OAuth2TokenType.ACCESS_TOKEN.equals(context.getTokenType())) {
                return;
            }
            AuthorizationGrantType grant = context.getAuthorizationGrantType();
            if (AuthorizationGrantType.TOKEN_EXCHANGE.equals(grant)
                    && context.getAuthorizationGrant() instanceof OAuth2TokenExchangeAuthenticationToken exchange
                    && !exchange.getResources().isEmpty()) {
                context.getClaims().audience(List.copyOf(exchange.getResources()));
            }
            // In a delegation, the principal is the pair: the subject, in whose name, and the actor.
            Object principal = context.getPrincipal() instanceof OAuth2TokenExchangeCompositeAuthenticationToken pair
                    ? pair.getSubject()
                    : context.getPrincipal();
            if ((AuthorizationGrantType.AUTHORIZATION_CODE.equals(grant)
                            || AuthorizationGrantType.TOKEN_EXCHANGE.equals(grant))
                    && principal instanceof Authentication person
                    && user.equals(person.getName())) {
                context.getClaims().claim("policy_number", policyNumber);
            }
        };
    }

    public static void main(String[] args) {
        SpringApplication.run(AuthorizationServerApplication.class, args);
    }
}
