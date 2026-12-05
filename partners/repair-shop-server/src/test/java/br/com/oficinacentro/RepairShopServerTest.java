package br.com.oficinacentro;

import static org.assertj.core.api.Assertions.assertThat;

import io.modelcontextprotocol.modern.McpSchema.CallToolResult;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The server of Oficina Centro, called by an MCP client, as the insurers call it. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RepairShopServerTest {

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
                        "--spring.ai.a2a.server.enabled=false",
                        "--spring.ai.mcp.client.streamable-http.connections.repair-shop.url=http://localhost:" + port,
                        "--spring.ai.mcp.client.streamable-http.connections.repair-shop.protocol=MODERN");
        List<SyncModernMcpConnection> connections = customer.<List<SyncModernMcpConnection>>getBeanProvider(
                        ResolvableType.forClassWithGenerics(List.class, SyncModernMcpConnection.class))
                .getObject();
        client = connections.get(0).client();
    }

    @AfterAll
    void disconnect() {
        customer.close();
    }

    @Test
    void theCatalogHasTheEstimateAndTheStatus() {
        assertThat(client.tools().list().tools().stream().map(Tool::name))
                .containsExactlyInAnyOrder("submitRepairEstimate", "getRepairStatus");
    }

    // The estimate in the words of the shop: items with a description and an amount, and the total of the shop.
    @Test
    void anEstimateHasTheItemsOfTheVehicleInTheShop() {
        JsonNode estimate = call("submitRepairEstimate", Map.of("claimNumber", "SIN-2026-000777", "plate", "BRA2E19"));

        assertThat(estimate.get("items")).hasSize(3);
        assertThat(estimate.get("total").decimalValue()).isEqualByComparingTo("5170.00");
        assertThat(estimate.get("status").asString()).isEqualTo("ENVIADO");
        assertThat(call("getRepairStatus", Map.of("plate", "BRA2E19"))
                        .get("status")
                        .asString())
                .isEqualTo("AGUARDANDO_AUTORIZACAO");
    }

    @Test
    void aVehicleThatIsNotInTheShopIsSaidSo() {
        assertThat(call("getRepairStatus", Map.of("plate", "XYZ9Z99"))
                        .get("status")
                        .asString())
                .isEqualTo("NAO_ESTA_NA_OFICINA");
    }

    private JsonNode call(String tool, Map<String, Object> arguments) {
        CallToolResult result = client.tool(tool).arguments(arguments).call();
        return json.readTree(((TextContent) result.content().get(0)).text());
    }
}
