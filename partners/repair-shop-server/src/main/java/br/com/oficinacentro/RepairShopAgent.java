package br.com.oficinacentro;

import java.util.List;
import org.a2aproject.sdk.server.agentexecution.AgentExecutor;
import org.a2aproject.sdk.spec.AgentCapabilities;
import org.a2aproject.sdk.spec.AgentCard;
import org.a2aproject.sdk.spec.AgentInterface;
import org.a2aproject.sdk.spec.AgentSkill;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The agent of Oficina Centro over A2A (lesson 15-12): the card at the well-known address, and the revision of an
 * estimate. An insurer sends a ceiling; the shop decides what it gives, by its own policy.
 */
@Configuration
class RepairShopAgent {

    @Bean
    AgentCard agentCard(@Value("${oficina.a2a.url:http://repair-shop:8080}") String url) {
        return AgentCard.builder()
                .name("Oficina Centro - orçamentos")
                .description("Agente de orçamentos da Oficina Centro, oficina referenciada de seguradoras.")
                .supportedInterfaces(List.of(new AgentInterface("JSONRPC", url)))
                .version("1.0.0")
                .capabilities(AgentCapabilities.builder()
                        .streaming(false)
                        .pushNotifications(false)
                        .build())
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

    @Bean
    AgentExecutor agentExecutor(Yard yard) {
        return new EstimateRevision(yard);
    }
}
