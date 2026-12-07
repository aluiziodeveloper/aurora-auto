package br.com.aurora.policyserver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.aurora.mcpsecurity.testing.TestIssuer;
import br.com.aurora.policy.adapters.memory.InMemoryPolicyRepository;
import br.com.aurora.policy.domain.AdjustmentFactor;
import br.com.aurora.policy.domain.Coverage;
import br.com.aurora.policy.domain.CoveragePeriod;
import br.com.aurora.policy.domain.CoverageType;
import br.com.aurora.policy.domain.Coverages;
import br.com.aurora.policy.domain.Deductible;
import br.com.aurora.policy.domain.LicensePlate;
import br.com.aurora.policy.domain.Policy;
import br.com.aurora.policy.domain.PolicyNumber;
import br.com.aurora.settings.MissingSettingsException;
import br.com.aurora.shared.domain.Money;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.cfg.JsonNodeFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * The policy server answers the requests of the 2026-07-28 spec, built by hand as in lesson 10-05: a POST with the
 * method in Mcp-Method and the version in MCP-Protocol-Version and in _meta. What a real MCP client sees is in
 * PolicyServerMcpClientTest (lesson 11-08).
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "AURORA_MCP_REQUEST_STATE_SECRET=" + PolicyServerTest.KEY,
            "AURORA_MCP_RESOURCE=" + PolicyServerTest.RESOURCE
        })
class PolicyServerTest {

    static final String VERSION = "2026-07-28";
    // Only for the tests: the key of a real server comes from the environment (ADR 0009, decision 6).
    static final String KEY = "a-key-for-the-tests-with-32-bytes-or-more";
    // The address the clients use for this server: the audience its tokens must have (lesson 13-06).
    static final String RESOURCE = "http://policy-server:8080/mcp";
    // The scopes of the assistance on this server, all of them, for the tests of what it serves (lesson 13-07).
    static final String[] SCOPES = {"policy.coverage.read", "policy.summary.read"};

    // The issuer of the tests, at an address known only when it starts (lesson 13-06).
    @DynamicPropertySource
    static void theIssuer(DynamicPropertyRegistry registry) {
        registry.add("AURORA_AUTH_ISSUER", TestIssuer::url);
    }

    @LocalServerPort
    int port;

    @Autowired
    InMemoryPolicyRepository policies;

    final JsonMapper json = JsonMapper.builder().build();

    // The snapshot of the catalog: keys in order, one per line, so the diff of a pull request shows the word that
    // changed. The published catalog is written to target, to be compared and, on purpose, copied over the snapshot.
    static final Path SNAPSHOT = Path.of("src/test/resources/catalog/tools.json");
    static final Path PUBLISHED = Path.of("target/catalog/tools.json");
    static final JsonMapper CANONICAL = JsonMapper.builder()
            .enable(JsonNodeFeature.WRITE_PROPERTIES_SORTED)
            .enable(SerializationFeature.INDENT_OUTPUT)
            .build();

    @BeforeEach
    void aPolicyWithGlass() {
        aPolicy("AUR-2026-000123");
    }

    private void aPolicy(String number) {
        policies.save(new Policy(
                PolicyNumber.parse(number),
                LicensePlate.parse("BRA2E19"),
                new CoveragePeriod(
                        LocalDate.now().minusMonths(6), LocalDate.now().plusMonths(6)),
                AdjustmentFactor.of("1.00"),
                Coverages.of(List.of(new Coverage(CoverageType.GLASS, new Deductible(Money.of("500.00")))))));
    }

    @Test
    void theCatalogHasTheTwoToolsOfThePolicyWithTheDescriptionsOfModule08() {
        JsonNode tools = request("tools/list", null, "{}").get("result").get("tools");

        assertThat(tools.valueStream().map(tool -> tool.get("name").asString()))
                .containsExactlyInAnyOrder("checkCoverage", "listCoverages");
        assertThat(tools.valueStream().map(tool -> tool.get("description").asString()))
                .allSatisfy(description -> assertThat(description)
                        .contains("OUTSIDE_PERIOD (a apólice não está vigente hoje")
                        .doesNotContainPattern("AUR-\\d{4}-\\d{6}"));
    }

    // The hints are for the clients of other companies: the Aurora decides confirmation by the tool name (ADR 0009).
    @Test
    void theToolsSayTheyOnlyReadTheDataOfTheAurora() {
        JsonNode tools = request("tools/list", null, "{}").get("result").get("tools");

        assertThat(tools.valueStream().map(tool -> tool.get("annotations")))
                .hasSize(2)
                .allSatisfy(hints -> {
                    assertThat(hints.get("readOnlyHint").asBoolean()).isTrue();
                    assertThat(hints.get("destructiveHint").asBoolean()).isFalse();
                    assertThat(hints.get("idempotentHint").asBoolean()).isTrue();
                    assertThat(hints.get("openWorldHint").asBoolean()).isFalse();
                });
    }

    @Test
    void aCallAnswersWithTheJsonTheModelReadInModule08() {
        JsonNode result = request(
                        "tools/call",
                        "checkCoverage",
                        "{\"name\":\"checkCoverage\",\"arguments\":"
                                + "{\"policyNumber\":\"AUR-2026-000123\",\"coverage\":\"GLASS\"}}")
                .get("result");

        assertThat(result.get("isError").asBoolean()).isFalse();
        assertThat(result.get("content").get(0).get("text").asString())
                .isEqualTo("{\"answer\":{\"policyNumber\":\"AUR-2026-000123\",\"coverage\":\"GLASS\","
                        + "\"status\":\"COVERED\",\"deductible\":500.00}}");
    }

    // Lesson 11-06: the summary of the policy is a resource template, read by the code of the assistant.
    @Test
    void theSummaryOfThePolicyIsAResourceTemplate() {
        JsonNode templates =
                request("resources/templates/list", null, "{}").get("result").get("resourceTemplates");

        assertThat(templates
                        .valueStream()
                        .map(template -> template.get("uriTemplate").asString()))
                .containsExactly("aurora://policies/{policyNumber}");
    }

    @Test
    void aReadAnswersWithTheTextOfTheSummary() {
        JsonNode result = request(
                        "resources/read",
                        "aurora://policies/AUR-2026-000123",
                        "{\"uri\":\"aurora://policies/AUR-2026-000123\"}")
                .get("result");

        assertThat(result.get("contents").get(0).get("text").asString())
                .startsWith("Apólice AUR-2026-000123, vigente de ")
                .endsWith("Coberturas hoje: vidros, com franquia de R$ 500,00.");
    }

    // The spec: a resource that does not exist is a JSON-RPC error -32602, and never an empty or made-up content.
    @Test
    void aPolicyThatDoesNotExistIsAProtocolError() {
        JsonNode answer = request(
                "resources/read",
                "aurora://policies/AUR-2026-000999",
                "{\"uri\":\"aurora://policies/AUR-2026-000999\"}");

        assertThat(answer.has("result")).isFalse();
        assertThat(answer.get("error").get("code").asInt()).isEqualTo(-32602);
        assertThat(answer.get("error").get("data").get("uri").asString())
                .isEqualTo("aurora://policies/AUR-2026-000999");
    }

    @Test
    void thePromptOfTheMenuAsksForTheNumberOfThePolicy() {
        JsonNode prompts = request("prompts/list", null, "{}").get("result").get("prompts");

        assertThat(prompts.valueStream().map(prompt -> prompt.get("name").asString()))
                .containsExactly("myCoverages");
        assertThat(prompts.get(0).get("arguments").get(0).get("name").asString())
                .isEqualTo("policyNumber");
        assertThat(prompts.get(0).get("arguments").get(0).get("required").asBoolean())
                .isTrue();
    }

    @Test
    void thePromptIsAMessageOfTheInsured() {
        JsonNode message = request(
                        "prompts/get",
                        "myCoverages",
                        "{\"name\":\"myCoverages\",\"arguments\":{\"policyNumber\":\"AUR-2026-000123\"}}")
                .get("result")
                .get("messages")
                .get(0);

        assertThat(message.get("role").asString()).isEqualTo("user");
        assertThat(message.get("content").get("text").asString())
                .isEqualTo(
                        "Quais coberturas a minha apólice AUR-2026-000123 tem hoje, e qual é a franquia de cada uma?");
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
                                PolicyServerApplication.class,
                                "--server.port=0",
                                "--AURORA_AUTH_ISSUER=" + TestIssuer.url(),
                                "--AURORA_MCP_RESOURCE=" + RESOURCE)
                        .close())
                .isInstanceOf(MissingSettingsException.class)
                .hasMessageContaining("AURORA_MCP_REQUEST_STATE_SECRET");
        assertThatThrownBy(() -> SpringApplication.run(
                                PolicyServerApplication.class,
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

    // Lesson 13-08 (RN03): Maria logged in with the app, and her token carries the number of her policy.
    static final String MARIA = TestIssuer.policyholder("maria", "AUR-2026-000123", RESOURCE, SCOPES);

    @Test
    void aPolicyholderReadsTheirPolicy() {
        JsonNode result = requestAs(
                        MARIA,
                        VERSION,
                        "resources/read",
                        "aurora://policies/AUR-2026-000123",
                        "{\"uri\":\"aurora://policies/AUR-2026-000123\"}")
                .get("result");

        assertThat(result.get("contents").get(0).get("text").asString()).startsWith("Apólice AUR-2026-000123");
    }

    // INC-13: the policies were read by their sequential numbers, and "Resource not found" told which ones exist. The
    // policy of someone else is answered as one that does not exist.
    @Test
    void thePolicyOfSomeoneElseIsAnsweredAsOneThatDoesNotExist() {
        aPolicy("AUR-2026-000124");

        assertThat(readAs(MARIA, "AUR-2026-000124").toString().replace("000124", "(number)"))
                .isEqualTo(readAs(MARIA, "AUR-2026-000999").toString().replace("000999", "(number)"));
        assertThat(checkCoverageAs(MARIA, "AUR-2026-000124"))
                .isEqualTo(
                        "{\"problem\":\"Não existe apólice com o número AUR-2026-000124.\",\"instruction\":"
                                + "\"Peça ao segurado para conferir o número da apólice. Não afirme cobertura nem franquia.\"}");
    }

    // The shop of INC-13: which claims are its work, the Aurora does not know yet (module 15), so it reads no policy.
    @Test
    void aClientThatIsNotOfTheAuroraReadsNoPolicy() {
        String shop = TestIssuer.token("oficina-centro", RESOURCE, SCOPES);

        assertThat(readAs(shop, "AUR-2026-000123").get("error").get("message").asString())
                .isEqualTo("Resource not found");
    }

    // Lesson 14-10 (T20): the assistance was the confused deputy of 14-09, and read, with its own token, every policy
    // whose number a conversation wrote. By itself, it now reads no policy: in a conversation, it reads in the name of
    // the policyholder, with the token traded for this server. The adjuster still decides on any claim.
    @Test
    void theAssistanceByItselfReadsNoPolicy() {
        aPolicy("AUR-2026-000124");
        String assistance = TestIssuer.token("aurora-assistance", RESOURCE, SCOPES);

        assertThat(checkCoverageAs(assistance, "AUR-2026-000124"))
                .startsWith("{\"problem\":\"Não existe apólice com o número AUR-2026-000124.");
        assertThat(checkCoverageAs(TestIssuer.token("aurora-adjuster", RESOURCE, SCOPES), "AUR-2026-000124"))
                .doesNotContain("problem");
    }

    @Test
    void inTheNameOfMariaTheAssistanceReadsHerPolicyAndNotTheNeighbors() {
        aPolicy("AUR-2026-000124");
        String onBehalf = TestIssuer.onBehalf("maria", "AUR-2026-000123", "aurora-assistance", RESOURCE, SCOPES);

        assertThat(checkCoverageAs(onBehalf, "AUR-2026-000123")).doesNotContain("problem");
        assertThat(checkCoverageAs(onBehalf, "AUR-2026-000124"))
                .startsWith("{\"problem\":\"Não existe apólice com o número AUR-2026-000124.");
    }

    private JsonNode readAs(String token, String number) {
        return requestAs(
                token,
                VERSION,
                "resources/read",
                "aurora://policies/" + number,
                "{\"uri\":\"aurora://policies/" + number + "\"}");
    }

    private String checkCoverageAs(String token, String number) {
        return requestAs(
                        token,
                        VERSION,
                        "tools/call",
                        "checkCoverage",
                        "{\"name\":\"checkCoverage\",\"arguments\":{\"policyNumber\":\"" + number
                                + "\",\"coverage\":\"GLASS\"}}")
                .get("result")
                .get("content")
                .get(0)
                .get("text")
                .asString();
    }

    @Test
    void theShopWithTheScopeOfTheInspectionDoesNotSeeThePolicies() {
        String shop = TestIssuer.token("oficina-centro", RESOURCE, "inspection.status.read");

        assertThat(refusal(shop, "tools/list", null))
                .isEqualTo(
                        "403 Bearer error=\"insufficient_scope\", scope=\"policy.coverage.read policy.summary.read\"");
    }

    @Test
    void aTokenForTheCoveragesDoesNotReadThePolicy() {
        String coverages = TestIssuer.token("aurora-assistance", RESOURCE, "policy.coverage.read");

        assertThat(refusal(coverages, "resources/read", "aurora://policies/AUR-2026-000123"))
                .isEqualTo("403 Bearer error=\"insufficient_scope\", scope=\"policy.summary.read\"");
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
        return requestAs(TestIssuer.token("aurora-adjuster", RESOURCE, SCOPES), version, method, name, params);
    }

    // Lesson 13-08: the same request, with the token of who asks.
    private JsonNode requestAs(String token, String version, String method, @Nullable String name, String params) {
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
                .header("Authorization", "Bearer " + token);
        if (name != null) {
            post.header("Mcp-Name", name);
        }
        // The body even with an error: a JSON-RPC error goes with the HTTP status 400.
        return post.body(body).exchange((sent, response) -> json.readTree(response.bodyTo(String.class)));
    }
}
