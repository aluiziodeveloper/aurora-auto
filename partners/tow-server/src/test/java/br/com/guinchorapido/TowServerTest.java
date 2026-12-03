package br.com.guinchorapido;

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

/** The server of Guincho Rápido, called by an MCP client, as its customers call it. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TowServerTest {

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
                        "--spring.ai.mcp.client.streamable-http.connections.tow.url=http://localhost:" + port,
                        "--spring.ai.mcp.client.streamable-http.connections.tow.protocol=MODERN");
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
    void theCatalogHasTheTowAndTheRentalCar() {
        assertThat(client.tools().list().tools().stream().map(Tool::name))
                .containsExactlyInAnyOrder("dispatchTow", "bookRentalCar");
    }

    // RN10 of the Aurora, kept by the partner: the same request twice sends one tow truck.
    @Test
    void theSameRequestTwiceIsTheSameDispatch() {
        Map<String, Object> request =
                Map.of("requestId", "aurora-claim-1-tow", "plate", "BRA2E19", "address", "Avenida Paulista, 1000");

        JsonNode first = call("dispatchTow", request);
        JsonNode again = call("dispatchTow", request);
        JsonNode other = call(
                "dispatchTow",
                Map.of("requestId", "aurora-claim-2-tow", "plate", "RIO2A18", "address", "Rua Augusta, 500"));

        assertThat(again).isEqualTo(first);
        assertThat(other.get("dispatchNumber")).isNotEqualTo(first.get("dispatchNumber"));
        assertThat(first.get("status").asString()).isEqualTo("DESPACHADO");
    }

    @Test
    void theSameRentalRequestTwiceIsTheSameBooking() {
        Map<String, Object> request = Map.of("requestId", "aurora-claim-1-car", "plate", "BRA2E19", "days", 7);

        assertThat(call("bookRentalCar", request)).isEqualTo(call("bookRentalCar", request));
    }

    private JsonNode call(String tool, Map<String, Object> arguments) {
        CallToolResult result = client.tool(tool).arguments(arguments).call();
        return json.readTree(((TextContent) result.content().get(0)).text());
    }
}
