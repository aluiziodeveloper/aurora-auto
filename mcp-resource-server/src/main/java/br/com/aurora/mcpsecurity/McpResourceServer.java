package br.com.aurora.mcpsecurity;

import java.util.Collection;
import java.util.List;
import javax.sql.DataSource;
import org.springaicommunity.mcp.security.server.config.McpServerOAuth2Configurer;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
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
import org.springframework.security.web.access.intercept.AuthorizationFilter;

/**
 * An MCP server of the Aurora as an OAuth 2.1 resource server (lesson 13-06): every request needs a token that the
 * issuer of the Aurora signed for this server, with the scope of what it asks (13-07). Imported by the policy, claims
 * and inspection servers.
 *
 * <p>The address of the server is configured, never taken from the request: the library computes it from the URL of
 * the request, whose host the client writes, and a token for another server passed with that server's Host.
 *
 * <p>Each call a server serves goes to its audit trail, in its database (RN13, T07, lesson 16-07): a server with no
 * database does not start.
 */
@Configuration(proxyBeanMethods = false)
public class McpResourceServer {

    @Bean
    SecurityFilterChain mcpResourceServer(HttpSecurity http, Environment environment, McpAuditTrail trail) {
        String issuer = environment.getRequiredProperty("AURORA_AUTH_ISSUER");
        String resource = environment.getRequiredProperty("AURORA_MCP_RESOURCE");
        String name = environment.getRequiredProperty("spring.ai.mcp.server.name");
        McpScopes scopes = new McpScopes(Binder.get(environment)
                .bind("aurora.mcp.scopes", Bindable.mapOf(String.class, String.class))
                .orElseThrow(() -> new IllegalStateException("aurora.mcp.scopes is empty: no tool would be served")));
        return http.authorizeHttpRequests(requests -> requests.anyRequest().access(scopes))
                // No session and no cookie: the only credential is the Authorization header, which a browser never
                // sends on its own. Left on, CSRF refused a request with no token with 403, before the 401 (13-07).
                .csrf(csrf -> csrf.disable())
                // After the authorization: the trail knows who asks, and records only what the server serves.
                .addFilterAfter(trail.filter(), AuthorizationFilter.class)
                .with(
                        McpServerOAuth2Configurer.mcpServerOAuth2(),
                        mcp -> mcp.authorizationServer(issuer)
                                .jwtDecoder(decoder(issuer, resource))
                                .protectedResourceMetadataCustomizer(metadata -> metadata.resource(resource)
                                        .authorizationServer(issuer)
                                        .resourceName(name))
                                .oauth2ResourceServer(resourceServer ->
                                        resourceServer.accessDeniedHandler(scopes.insufficientScope())))
                .build();
    }

    // RN13 and T07 (lesson 16-07): not a bean of type Filter, which Spring Boot would also put in front of the chain.
    @Bean
    McpAuditTrail mcpAuditTrail(DataSource dataSource, Environment environment) {
        return new McpAuditTrail(dataSource, environment.getRequiredProperty("spring.ai.mcp.server.name"));
    }

    // The clients that act for the Aurora, and read the data of every policyholder (lesson 13-08). None is the safe
    // default: with no list, only a policyholder reads, and only their own policy.
    @Bean
    McpCallers mcpCallers(Environment environment) {
        return new McpCallers(Binder.get(environment)
                .bind("aurora.mcp.aurora-clients", Bindable.listOf(String.class))
                .orElse(List.of()));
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
