package br.com.oficinacentro;

import java.lang.reflect.Field;
import java.util.Collection;
import org.a2aproject.sdk.server.auth.TaskAuthorizationProvider;
import org.a2aproject.sdk.server.requesthandlers.DefaultRequestHandler;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.SupplierJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.util.ReflectionUtils;

/**
 * Who calls the agent of the shop (lesson 15-14). The card is public: it says how to authenticate. The MCP server stays
 * as it was (D95). Everything else needs a token of the issuer of the Aurora, for this shop, with the scope of the
 * revision; and each task, the client that created it.
 */
@Configuration
class AgentSecurity {

    @Bean
    SecurityFilterChain onlyTheInsurers(
            HttpSecurity http, @Value("${oficina.a2a.issuer}") String issuer, @Value("${oficina.a2a.url}") String url)
            throws Exception {
        return http.authorizeHttpRequests(requests -> requests.requestMatchers(
                                "/.well-known/agent-card.json", "/mcp", "/mcp/**", "/error")
                        .permitAll()
                        .anyRequest()
                        .hasAuthority("SCOPE_" + RepairShopAgent.SCOPE))
                // No session and no cookie: the only credential is the Authorization header.
                .csrf(csrf -> csrf.disable())
                .oauth2ResourceServer(server -> server.jwt(jwt -> jwt.decoder(decoder(issuer, url))))
                .build();
    }

    @Bean
    TaskAuthorizationProvider taskOwners() {
        return new TaskOwners();
    }

    // The autoconfiguration of spring-ai-a2a 0.4.0 hands the provider to the builder of the request handler of the SDK
    // 1.4.0, and Spring then runs the @PostConstruct of the handler, written for CDI, which reads the provider again
    // from
    // a CDI Instance that Spring never fills: the provider ends null, and every task is "not found" (lesson 15-14). Put
    // back after the initialization, until the library keeps it.
    @Bean
    static BeanPostProcessor taskOwnersKept(ObjectProvider<TaskAuthorizationProvider> owners) {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String name) {
                if (bean instanceof DefaultRequestHandler handler) {
                    Field provider = ReflectionUtils.findField(
                            DefaultRequestHandler.class, "authorizationProvider", TaskAuthorizationProvider.class);
                    if (provider == null) {
                        throw new IllegalStateException("The request handler of the SDK changed: no provider field");
                    }
                    ReflectionUtils.makeAccessible(provider);
                    ReflectionUtils.setField(provider, handler, owners.getObject());
                }
                return bean;
            }
        };
    }

    // The signature with the keys the issuer publishes, the issuer and the validity, and this shop in the audience
    // (RFC 8707): a token the Aurora got for one of its own servers does not open the shop. The keys are asked at the
    // first token: the shop starts with the issuer down.
    private static JwtDecoder decoder(String issuer, String url) {
        return new SupplierJwtDecoder(() -> {
            NimbusJwtDecoder decoder =
                    NimbusJwtDecoder.withIssuerLocation(issuer).build();
            decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                    JwtValidators.createDefaultWithIssuer(issuer),
                    new JwtClaimValidator<Collection<String>>(
                            JwtClaimNames.AUD, audience -> audience != null && audience.contains(url))));
            return decoder;
        });
    }
}
