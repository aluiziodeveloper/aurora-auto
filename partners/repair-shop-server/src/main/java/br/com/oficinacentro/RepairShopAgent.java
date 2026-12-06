package br.com.oficinacentro;

import java.util.List;
import java.util.Map;
import org.a2aproject.sdk.server.agentexecution.AgentExecutor;
import org.a2aproject.sdk.spec.AgentCapabilities;
import org.a2aproject.sdk.spec.AgentCard;
import org.a2aproject.sdk.spec.AgentInterface;
import org.a2aproject.sdk.spec.AgentSkill;
import org.a2aproject.sdk.spec.HTTPAuthSecurityScheme;
import org.a2aproject.sdk.spec.SecurityRequirement;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.converter.HttpMessageConverter;

/**
 * The agent of Oficina Centro over A2A (lesson 15-12): the card at the well-known address, and the revision of an
 * estimate. An insurer sends a ceiling; the shop decides what it gives, by its own policy.
 */
@Configuration
class RepairShopAgent {

    // The one scope of the agent: an insurer asks for the revision of an estimate.
    static final String SCOPE = "repair-shop.estimate.revise";

    @Bean
    AgentCard agentCard(@Value("${oficina.a2a.url}") String url, @Value("${oficina.a2a.issuer}") String issuer) {
        return AgentCard.builder()
                .name("Oficina Centro - orçamentos")
                .description("Agente de orçamentos da Oficina Centro, oficina referenciada de seguradoras.")
                .supportedInterfaces(List.of(new AgentInterface("JSONRPC", url)))
                .version("1.0.0")
                .capabilities(AgentCapabilities.builder()
                        .streaming(false)
                        .pushNotifications(false)
                        .build())
                // How to call it: a bearer token of the issuer of the Aurora, by client_credentials, with this shop as
                // the resource (lesson 15-14). An OAuth2 scheme with only the client_credentials flow breaks the mapper
                // of the SDK 1.4.0 (a null authorizationCode), so the card says bearer, and the description the rest.
                .securitySchemes(Map.of(
                        "aurora",
                        HTTPAuthSecurityScheme.builder()
                                .scheme("Bearer")
                                .bearerFormat("JWT")
                                .description("Token da Aurora por client_credentials em " + issuer + "/oauth2/token,"
                                        + " com resource " + url + " e o escopo " + SCOPE + ".")
                                .build()))
                .securityRequirements(List.of(SecurityRequirement.builder()
                        .scheme("aurora", List.of(SCOPE))
                        .build()))
                .defaultInputModes(List.of("application/json"))
                .defaultOutputModes(List.of("application/json", "text/plain"))
                .skills(List.of(AgentSkill.builder()
                        .id("revisar-orcamento")
                        .name("Revisar orçamento")
                        .description("Revisa o orçamento de um veículo da oficina até o teto pedido pela seguradora,"
                                + " pela política da oficina. Pedido: claimNumber, plate e ceiling, como dado.")
                        .tags(List.of("orçamento", "reparo"))
                        .build()))
                .build();
    }

    // The card in the JSON of the protocol, before Jackson (lesson 15-14).
    @Bean
    HttpMessageConverter<AgentCard> agentCardJson() {
        return new AgentCardJson();
    }

    @Bean
    AgentExecutor agentExecutor(Yard yard) {
        return new EstimateRevision(yard);
    }
}
