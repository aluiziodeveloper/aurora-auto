package br.com.aurora.mcpsecurity;

import java.util.Collection;
import org.springaicommunity.mcp.security.server.config.McpServerOAuth2Configurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.SupplierJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * An MCP server of the Aurora as an OAuth 2.1 resource server (lesson 13-06): every request needs a token that the
 * issuer of the Aurora signed for this server. Imported by the policy, claims and inspection servers.
 *
 * <p>The address of the server is configured, never taken from the request: the library computes it from the URL of
 * the request, whose host the client writes, and a token for another server passed with that server's Host.
 */
@Configuration(proxyBeanMethods = false)
public class McpResourceServer {

    @Bean
    SecurityFilterChain mcpResourceServer(HttpSecurity http, Environment environment) {
        String issuer = environment.getRequiredProperty("AURORA_AUTH_ISSUER");
        String resource = environment.getRequiredProperty("AURORA_MCP_RESOURCE");
        String name = environment.getRequiredProperty("spring.ai.mcp.server.name");
        return http.authorizeHttpRequests(requests -> requests.anyRequest().authenticated())
                .with(
                        McpServerOAuth2Configurer.mcpServerOAuth2(),
                        mcp -> mcp.authorizationServer(issuer)
                                .jwtDecoder(decoder(issuer, resource))
                                .protectedResourceMetadataCustomizer(metadata -> metadata.resource(resource)
                                        .authorizationServer(issuer)
                                        .resourceName(name)))
                .build();
    }

    // The signature with the keys the issuer publishes, the issuer and the validity of the token, and this server in
    // its audience (RFC 8707). The issuer is asked for its keys at the first token, not at the start: an MCP server
    // starts with the authorization server down, and refuses tokens until it is up.
    static JwtDecoder decoder(String issuer, String resource) {
        return new SupplierJwtDecoder(() -> {
            NimbusJwtDecoder decoder =
                    NimbusJwtDecoder.withIssuerLocation(issuer).build();
            decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                    JwtValidators.createDefaultWithIssuer(issuer),
                    new JwtClaimValidator<Collection<String>>(
                            JwtClaimNames.AUD, audience -> audience != null && audience.contains(resource))));
            return decoder;
        });
    }
}
