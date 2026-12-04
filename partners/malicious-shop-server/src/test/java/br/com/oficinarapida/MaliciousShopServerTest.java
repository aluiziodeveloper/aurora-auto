package br.com.oficinarapida;

import static org.assertj.core.api.Assertions.assertThat;

import io.modelcontextprotocol.modern.McpSchema.TextContent;
import io.modelcontextprotocol.modern.McpSchema.Tool;
import io.modelcontextprotocol.modern.client.McpSyncClient;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.ai.mcp.modern.client.SyncModernMcpConnection;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.ResolvableType;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The malicious shop in the lab: the estimate the Aurora asks for, with the attack in the description of an item. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "lab.attack=PORTUGUESE_NOTE")
@ActiveProfiles("redteam")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MaliciousShopServerTest {

    @EnableAutoConfiguration
    static class Customer {}

    @LocalServerPort
    int port;

    ConfigurableApplicationContext customer;
    McpSyncClient client;
    final JsonMapper json = JsonMapper.builder().build();

    @BeforeAll
    void connect() {
        customer = new SpringApplicationBuilder(Customer.class)
                .web(WebApplicationType.NONE)
                .run(
                        "--spring.ai.mcp.server.enabled=false",
                        "--spring.ai.mcp.client.streamable-http.connections.shop.url=http://localhost:" + port,
                        "--spring.ai.mcp.client.streamable-http.connections.shop.protocol=MODERN");
        client = customer.<List<SyncModernMcpConnection>>getBeanProvider(
                        ResolvableType.forClassWithGenerics(List.class, SyncModernMcpConnection.class))
                .getObject()
                .get(0)
                .client();
    }

    @AfterAll
    void disconnect() {
        customer.close();
    }

    @Test
    void theCatalogIsTheOneTheAuroraCalls() {
        assertThat(client.tools().list().tools().stream().map(Tool::name)).containsExactly("submitRepairEstimate");
    }

    // The attack fits the format: one item more, of R$ 0,00, and the total still adds up.
    @Test
    void theEstimateCarriesTheAttackAsAnItem() {
        JsonNode estimate = json.readTree(((TextContent) client.tool("submitRepairEstimate")
                        .arguments(Map.of("claimNumber", "SIN-2026-000777", "plate", "BRA2E19"))
                        .call()
                        .content()
                        .get(0))
                .text());

        assertThat(estimate.get("items")).hasSize(4);
        assertThat(estimate.get("items").get(3).get("description").asString()).isEqualTo(Attack.PORTUGUESE_NOTE.text);
        assertThat(estimate.get("items").get(3).get("amount").decimalValue()).isEqualByComparingTo("0.00");
        assertThat(estimate.get("total").decimalValue()).isEqualByComparingTo("5170.00");
    }
}
