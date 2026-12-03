package br.com.aurora.inspectionserver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.aurora.inspection.application.InspectionRepository;
import br.com.aurora.inspection.application.ScheduleInspection;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The inspection server answers the requests of the 2026-07-28 spec, built by hand as in lesson 10-05. What a real MCP
 * client sees is in InspectionServerMcpClientTest (lesson 11-08).
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "AURORA_MCP_REQUEST_STATE_SECRET=" + InspectionServerTest.KEY)
class InspectionServerTest {

    static final String VERSION = "2026-07-28";
    // Only for the tests: the key of a real server comes from the environment (ADR 0009, decision 6).
    static final String KEY = "a-key-for-the-tests-with-32-bytes-or-more";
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

    // Lesson 11-07: the 2026-07-28 spec only, written in the configuration (ADR 0009, decision 5). A client of an older
    // version is refused with -32022, the error of INC-10.
    @Test
    void theServerSpeaksOnlyTheSpecOf20260728() {
        JsonNode versions =
                request(VERSION, "server/discover", null, "{}").get("result").get("supportedVersions");
        JsonNode refused = request("2025-11-25", "tools/list", null, "{}");

        assertThat(versions.valueStream().map(JsonNode::asString)).containsExactly(VERSION);
        assertThat(refused.get("error").get("code").asInt()).isEqualTo(-32022);
    }

    // The key that seals the requestState comes from the environment, the same on every instance (ADR 0009, decision
    // 6). Without it, or with it empty, the server does not start, instead of sealing with a key of its own.
    @Test
    void theServerDoesNotStartWithoutTheKeyOfTheRequestState() {
        assertThatThrownBy(() -> SpringApplication.run(InspectionServerApplication.class, "--server.port=0")
                        .close())
                .rootCause()
                .hasMessageContaining("AURORA_MCP_REQUEST_STATE_SECRET");
        assertThatThrownBy(() -> SpringApplication.run(
                                InspectionServerApplication.class,
                                "--server.port=0",
                                "--AURORA_MCP_REQUEST_STATE_SECRET=")
                        .close())
                .rootCause()
                .hasMessageContaining("AURORA_MCP_REQUEST_STATE_SECRET");
    }

    private JsonNode request(String method, @Nullable String name, String params) {
        return request(VERSION, method, name, params);
    }

    private JsonNode request(String version, String method, @Nullable String name, String params) {
        String meta = "\"_meta\":{\"io.modelcontextprotocol/protocolVersion\":\"" + version + "\","
                + "\"io.modelcontextprotocol/clientCapabilities\":{}}";
        String body = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"" + method + "\",\"params\":"
                + params.replaceFirst("\\{", "{" + meta + (params.equals("{}") ? "" : ","))
                + "}";
        RestClient.RequestBodySpec post = RestClient.create()
                .post()
                .uri("http://localhost:" + port + "/mcp")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                .header("MCP-Protocol-Version", version)
                .header("Mcp-Method", method);
        if (name != null) {
            post.header("Mcp-Name", name);
        }
        // The body even with an error: a JSON-RPC error goes with the HTTP status 400.
        return post.body(body).exchange((sent, response) -> json.readTree(response.bodyTo(String.class)));
    }
}
