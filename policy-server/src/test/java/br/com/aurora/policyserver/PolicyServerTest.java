package br.com.aurora.policyserver;

import static org.assertj.core.api.Assertions.assertThat;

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
import br.com.aurora.shared.domain.Money;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The policy server answers the requests of the 2026-07-28 spec, built by hand as in lesson 10-05: a POST with the
 * method in Mcp-Method and the version in MCP-Protocol-Version and in _meta. A real MCP client is lesson 11-08.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PolicyServerTest {

    static final String VERSION = "2026-07-28";

    @LocalServerPort
    int port;

    @Autowired
    InMemoryPolicyRepository policies;

    final JsonMapper json = JsonMapper.builder().build();

    @BeforeEach
    void aPolicyWithGlass() {
        policies.save(new Policy(
                PolicyNumber.parse("AUR-2026-000123"),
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
