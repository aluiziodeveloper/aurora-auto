package br.com.aurora.claimsserver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.aurora.claims.application.RepairEstimateRepository;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.RepairEstimate;
import br.com.aurora.claims.domain.RepairEstimateId;
import br.com.aurora.mcpsecurity.testing.TestIssuer;
import br.com.aurora.settings.MissingSettingsException;
import br.com.aurora.shared.domain.Money;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.cfg.JsonNodeFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * The claims server answers the requests of the 2026-07-28 spec, built by hand as in lesson 10-05. What a real MCP
 * client sees is in ClaimsServerMcpClientTest (lesson 11-08).
 */
// RN12 (lesson 13-09): the tool that writes exists only with the profile writes.
@ActiveProfiles("writes")
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "AURORA_MCP_REQUEST_STATE_SECRET=" + ClaimsServerTest.KEY,
            "AURORA_MCP_RESOURCE=" + ClaimsServerTest.RESOURCE
        })
class ClaimsServerTest {

    static final String VERSION = "2026-07-28";
    // Only for the tests: the key of a real server comes from the environment (ADR 0009, decision 6).
    static final String KEY = "a-key-for-the-tests-with-32-bytes-or-more";
    // The address the clients use for this server: the audience its tokens must have (lesson 13-06).
    static final String RESOURCE = "http://claims-server:8080/mcp";
    // The scopes of the assistance on this server, all of them, for the tests of what it serves (lesson 13-07).
    static final String[] SCOPES = {"claim.repair.authorize"};

    // The issuer of the tests, at an address known only when it starts (lesson 13-06).
    @DynamicPropertySource
    static void theIssuer(DynamicPropertyRegistry registry) {
        registry.add("AURORA_AUTH_ISSUER", TestIssuer::url);
    }

    @LocalServerPort
    int port;

    @Autowired
    RepairEstimateRepository estimates;

    final JsonMapper json = JsonMapper.builder().build();

    // The snapshot of the catalog: keys in order, one per line, so the diff of a pull request shows the word that
    // changed. The published catalog is written to target, to be compared and, on purpose, copied over the snapshot.
    static final Path SNAPSHOT = Path.of("src/test/resources/catalog/tools.json");
    static final Path PUBLISHED = Path.of("target/catalog/tools.json");
    static final JsonMapper CANONICAL = JsonMapper.builder()
            .enable(JsonNodeFeature.WRITE_PROPERTIES_SORTED)
            .enable(SerializationFeature.INDENT_OUTPUT)
            .build();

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
    // 6). Without it, or with it empty, the server does not start, instead of sealing with a key of its own. Since
    // lesson
    // 18-03, the settings module refuses it before the application starts, with every missing setting.
    @Test
    void theServerDoesNotStartWithoutTheKeyOfTheRequestState() {
        assertThatThrownBy(() -> SpringApplication.run(
                                ClaimsServerApplication.class,
                                "--server.port=0",
                                "--AURORA_AUTH_ISSUER=" + TestIssuer.url(),
                                "--AURORA_MCP_RESOURCE=" + RESOURCE)
                        .close())
                .isInstanceOf(MissingSettingsException.class)
                .hasMessageContaining("AURORA_MCP_REQUEST_STATE_SECRET");
        assertThatThrownBy(() -> SpringApplication.run(
                                ClaimsServerApplication.class,
                                "--server.port=0",
                                "--AURORA_AUTH_ISSUER=" + TestIssuer.url(),
                                "--AURORA_MCP_RESOURCE=" + RESOURCE,
                                "--AURORA_MCP_REQUEST_STATE_SECRET=")
                        .close())
                .isInstanceOf(MissingSettingsException.class)
                .hasMessageContaining("AURORA_MCP_REQUEST_STATE_SECRET");
    }

    // Lesson 11-09: the catalog is a contract with no version number (ADR 0009, decision 7). The tools the server
    // publishes are compared with the snapshot in the repository, word by word; a change fails the build until someone
    // copies the new catalog over the snapshot, in the same pull request, where the diff is reviewed (INC-11).
    @Test
    void theCatalogIsTheOneInTheSnapshot() throws IOException {
        // In the order of the names: the order of tools/list is not part of the contract.
        List<JsonNode> tools = request("tools/list", null, "{}")
                .get("result")
                .get("tools")
                .valueStream()
                .sorted(Comparator.comparing(tool -> tool.get("name").asString()))
                .toList();
        String published = CANONICAL.writeValueAsString(tools) + "\n";
        Files.createDirectories(PUBLISHED.getParent());
        Files.writeString(PUBLISHED, published);

        // The paths from the root of the repository, where the developer runs diff and cp.
        String module = Path.of("").toAbsolutePath().getFileName().toString();
        assertThat(published)
                .as(
                        "The catalog changed. Review it with diff -u %2$s/%3$s %2$s/%1$s; if the change is on purpose,"
                                + " cp %2$s/%1$s %2$s/%3$s",
                        PUBLISHED, module, SNAPSHOT)
                .isEqualTo(Files.readString(SNAPSHOT));
    }

    // Lesson 13-06: a request with no token gets no answer, only where to find one.
    @Test
    void withNoTokenThereIsNoAnswer() {
        int status = RestClient.create()
                .post()
                .uri("http://localhost:" + port + "/mcp")
                .contentType(MediaType.APPLICATION_JSON)
                .header("MCP-Protocol-Version", VERSION)
                .header("Mcp-Method", "tools/list")
                .body("{}")
                .exchange((sent, response) -> response.getStatusCode().value());

        assertThat(status).isEqualTo(401);
    }

    @Test
    void theShopDoesNotAuthorizeARepair() {
        String shop = TestIssuer.token("oficina-centro", RESOURCE, "inspection.status.read");

        assertThat(refusal(shop, "tools/call", "authorizeRepair"))
                .isEqualTo("403 Bearer error=\"insufficient_scope\", scope=\"claim.repair.authorize\"");
    }

    // Lesson 13-07: the status of a request and the challenge of a refusal, for a token and a name.
    private String refusal(String token, String method, @Nullable String name) {
        RestClient.RequestBodySpec post = RestClient.create()
                .post()
                .uri("http://localhost:" + port + "/mcp")
                .contentType(MediaType.APPLICATION_JSON)
                .header("MCP-Protocol-Version", VERSION)
                .header("Mcp-Method", method)
                .header("Authorization", "Bearer " + token);
        if (name != null) {
            post.header("Mcp-Name", name);
        }
        return post.body("{}")
                .exchange((sent, response) -> response.getStatusCode().value() + " "
                        + response.getHeaders().getFirst("WWW-Authenticate"));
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
                .header("Mcp-Method", method)
                .header("Authorization", "Bearer " + TestIssuer.token("aurora-assistance", RESOURCE, SCOPES));
        if (name != null) {
            post.header("Mcp-Name", name);
        }
        // The body even with an error: a JSON-RPC error goes with the HTTP status 400.
        return post.body(body).exchange((sent, response) -> json.readTree(response.bodyTo(String.class)));
    }
}
