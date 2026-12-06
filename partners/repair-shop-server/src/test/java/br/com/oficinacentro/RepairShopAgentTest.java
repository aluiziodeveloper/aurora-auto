package br.com.oficinacentro;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.mcpsecurity.testing.TestIssuer;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The agent of Oficina Centro, called over A2A as an insurer calls it: JSON-RPC on HTTP, the card at the well-known
 * address, a message with the data of the request, and a task with the answer of the shop. With the token of the
 * Aurora for the shop, from lesson 15-14.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RepairShopAgentTest {

    @DynamicPropertySource
    static void issuer(DynamicPropertyRegistry registry) {
        registry.add("oficina.a2a.issuer", TestIssuer::url);
    }

    static final String TOKEN =
            TestIssuer.token("aurora-assistance", "http://repair-shop:8080", "repair-shop.estimate.revise");

    @LocalServerPort
    int port;

    final HttpClient http = HttpClient.newHttpClient();
    final JsonMapper json = JsonMapper.builder().build();

    @Test
    void theCardOffersTheRevisionOfAnEstimate() throws Exception {
        JsonNode card = json.readTree(http.send(
                        HttpRequest.newBuilder(uri("/.well-known/agent-card.json"))
                                .build(),
                        HttpResponse.BodyHandlers.ofString())
                .body());

        assertThat(card.get("skills").get(0).get("id").asString()).isEqualTo("revisar-orcamento");
        assertThat(card.get("defaultInputModes").toString()).contains("application/json");
    }

    // The policy of the shop: no discount on parts, up to 15% on the labor. A ceiling it reaches comes back as items.
    // The amounts go as text with the cents: a number in the data of A2A goes as a double.
    @Test
    void aCeilingTheShopReachesComesBackAsItems() throws Exception {
        JsonNode task = revise(Map.of("claimNumber", "SIN-2026-000777", "plate", "BRA2E19", "ceiling", "5000.00"));

        assertThat(task.at("/status/state").asString()).isEqualTo("TASK_STATE_COMPLETED");
        JsonNode estimate = data(task);
        assertThat(estimate.get("total").asString()).isEqualTo("5000.00");
        assertThat(estimate.get("items").get(2).get("amount").asString()).isEqualTo("2230.00");
    }

    @Test
    void aCeilingBelowThePolicyGetsTheBestOfferOfTheShop() throws Exception {
        JsonNode task = revise(Map.of("claimNumber", "SIN-2026-000777", "plate", "BRA2E19", "ceiling", "4500.00"));

        assertThat(task.at("/status/state").asString()).isEqualTo("TASK_STATE_COMPLETED");
        assertThat(data(task).get("total").asString()).isEqualTo("4810.00");
    }

    @Test
    void aVehicleThatIsNotInTheShopIsRejected() throws Exception {
        JsonNode task = revise(Map.of("claimNumber", "SIN-2026-000777", "plate", "XYZ9Z99", "ceiling", "5000.00"));

        assertThat(task.at("/status/state").asString()).isEqualTo("TASK_STATE_REJECTED");
    }

    @Test
    void aRequestWithoutTheDataIsRejected() throws Exception {
        JsonNode task = send(Map.of("text", "Revise o orçamento do sinistro SIN-2026-000777, por favor."));

        assertThat(task.at("/status/state").asString()).isEqualTo("TASK_STATE_REJECTED");
    }

    private JsonNode revise(Map<String, String> request) throws Exception {
        return send(Map.of("data", request));
    }

    private JsonNode send(Map<String, Object> part) throws Exception {
        Map<String, Object> body = Map.of(
                "jsonrpc",
                "2.0",
                "id",
                1,
                "method",
                "SendMessage",
                "params",
                Map.of(
                        "message",
                        Map.of(
                                "role", "ROLE_USER",
                                "messageId", UUID.randomUUID().toString(),
                                "parts", List.of(part))));
        HttpResponse<String> response = http.send(
                HttpRequest.newBuilder(uri("/"))
                        .header("Content-Type", "application/json")
                        .header("A2A-Version", "1.0")
                        .header("Authorization", "Bearer " + TOKEN)
                        .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        return json.readTree(response.body()).at("/result/task");
    }

    private static JsonNode data(JsonNode task) {
        for (JsonNode part : task.at("/artifacts/0/parts")) {
            if (part.has("data")) {
                return part.get("data");
            }
        }
        throw new AssertionError("no data in the answer of the shop: " + task);
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }
}
