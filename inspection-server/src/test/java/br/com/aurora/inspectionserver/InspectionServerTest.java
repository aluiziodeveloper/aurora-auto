package br.com.aurora.inspectionserver;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.inspection.application.InspectionRepository;
import br.com.aurora.inspection.application.ScheduleInspection;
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
 * The inspection server answers the requests of the 2026-07-28 spec, built by hand as in lesson 10-05. A real MCP
 * client is lesson 11-08.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class InspectionServerTest {

    static final String VERSION = "2026-07-28";
    static final String CLAIM = "7c9e6679-7425-40de-944b-e07fc1f90ae7";

    @LocalServerPort
    int port;

    @Autowired
    InspectionRepository inspections;

    final JsonMapper json = JsonMapper.builder().build();

    @Test
    void theCatalogHasTheToolOfTheProgressOfAnInspection() {
        JsonNode tools = request("tools/list", null, "{}").get("result").get("tools");

        assertThat(tools.valueStream().map(tool -> tool.get("name").asString())).containsExactly("inspectionStatus");
        assertThat(tools.get(0).get("description").asString()).contains("A resposta não traz valores.");
    }

    // The tool only reads, the same answer twice, and only the data of the Aurora: the hints of the policy tools.
    @Test
    void theToolSaysItOnlyReads() {
        JsonNode hints = request("tools/list", null, "{}")
                .get("result")
                .get("tools")
                .get(0)
                .get("annotations");

        assertThat(hints.get("readOnlyHint").asBoolean()).isTrue();
        assertThat(hints.get("destructiveHint").asBoolean()).isFalse();
        assertThat(hints.get("idempotentHint").asBoolean()).isTrue();
        assertThat(hints.get("openWorldHint").asBoolean()).isFalse();
    }

    @Test
    void aCallAnswersWhereTheInspectionOfTheClaimIs() {
        new ScheduleInspection(inspections).schedule(UUID.fromString(CLAIM), "BRA2E19");

        JsonNode result = request(
                        "tools/call",
                        "inspectionStatus",
                        "{\"name\":\"inspectionStatus\",\"arguments\":{\"claimId\":\"" + CLAIM + "\"}}")
                .get("result");

        assertThat(result.get("isError").asBoolean()).isFalse();
        assertThat(result.get("content").get(0).get("text").asString())
                .isEqualTo("{\"answer\":{\"claimId\":\"" + CLAIM + "\",\"status\":\"SCHEDULED\"}}");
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
