package br.com.aurora.claimsserver;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.claims.application.RepairEstimateRepository;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.RepairEstimate;
import br.com.aurora.claims.domain.RepairEstimateId;
import br.com.aurora.shared.domain.Money;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The claims server answers the requests of the 2026-07-28 spec, built by hand as in lesson 10-05. A real MCP client is
 * lesson 11-08.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ClaimsServerTest {

    static final String VERSION = "2026-07-28";

    @LocalServerPort
    int port;

    @Autowired
    RepairEstimateRepository estimates;

    final JsonMapper json = JsonMapper.builder().build();

    @Test
    void theCatalogHasTheToolOfModule08() {
        JsonNode tools = request("tools/list", null, "{}").get("result").get("tools");

        assertThat(tools.valueStream().map(tool -> tool.get("name").asString())).containsExactly("authorizeRepair");
        assertThat(tools.get(0).get("description").asString())
                .contains("Acima da alçada automática da Aurora, um regulador decide");
    }

    // An authorization changes the estimate for good (RN11), and a second call changes nothing: the hints say so to the
    // clients of other companies. The Aurora decides confirmation by the tool name (ADR 0009).
    @Test
    void theToolSaysItChangesTheEstimateForGood() {
        JsonNode hints = request("tools/list", null, "{}")
                .get("result")
                .get("tools")
                .get(0)
                .get("annotations");

        assertThat(hints.get("readOnlyHint").asBoolean()).isFalse();
        assertThat(hints.get("destructiveHint").asBoolean()).isTrue();
        assertThat(hints.get("idempotentHint").asBoolean()).isTrue();
        assertThat(hints.get("openWorldHint").asBoolean()).isFalse();
    }

    @Test
    void aCallAuthorizesWithTheJsonTheModelReadInModule08() {
        String id = UUID.randomUUID().toString();
        estimates.save(RepairEstimate.submit(
                new RepairEstimateId(UUID.fromString(id)),
                new ClaimId(UUID.randomUUID()),
                "Oficina Centro",
                Money.of("3200.00")));

        JsonNode result = request(
                        "tools/call",
                        "authorizeRepair",
                        "{\"name\":\"authorizeRepair\",\"arguments\":{\"estimateId\":\"" + id + "\"}}")
                .get("result");

        assertThat(result.get("isError").asBoolean()).isFalse();
        assertThat(result.get("content").get(0).get("text").asString())
                .isEqualTo("{\"answer\":{\"estimateId\":\"" + id + "\",\"status\":\"AUTHORIZED\"}}");
    }

    private JsonNode request(String method, @Nullable String name, String params) {
        String meta = "\"_meta\":{\"io.modelcontextprotocol/protocolVersion\":\"" + VERSION + "\","
                + "\"io.modelcontextprotocol/clientCapabilities\":{}}";
        String body = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"" + method + "\",\"params\":"
                + params.replaceFirst("\\{", "{" + meta + (params.equals("{}") ? "" : ","))
                + "}";
        RestClient.RequestBodySpec post = RestClient.create()
                .post()
                .uri("http://localhost:" + port + "/mcp")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                .header("MCP-Protocol-Version", VERSION)
                .header("Mcp-Method", method);
        if (name != null) {
            post.header("Mcp-Name", name);
        }
        return json.readTree(post.body(body).retrieve().body(String.class));
    }
}
