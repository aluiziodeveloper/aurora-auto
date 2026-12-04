package br.com.aurora.claimsserver;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.claims.application.RepairEstimateRepository;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.EstimateStatus;
import br.com.aurora.claims.domain.RepairEstimate;
import br.com.aurora.claims.domain.RepairEstimateId;
import br.com.aurora.mcpsecurity.testing.TestIssuer;
import br.com.aurora.shared.domain.Money;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;

/**
 * RN12 (lesson 13-09): a tool that writes exists only with the right scope and in the right environment. With no
 * profile writes, the claims server has no authorizeRepair: not in the catalog, and a call changes nothing, whatever
 * the token.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "AURORA_MCP_REQUEST_STATE_SECRET=" + ClaimsServerTest.KEY,
            "AURORA_MCP_RESOURCE=" + ClaimsServerTest.RESOURCE
        })
class ClaimsServerWithoutWritesTest {

    @DynamicPropertySource
    static void theIssuer(DynamicPropertyRegistry registry) {
        registry.add("AURORA_AUTH_ISSUER", TestIssuer::url);
    }

    @LocalServerPort
    int port;

    @Autowired
    RepairEstimateRepository estimates;

    final String assistance = TestIssuer.token("aurora-assistance", ClaimsServerTest.RESOURCE, ClaimsServerTest.SCOPES);

    @Test
    void theCatalogHasNoToolThatWrites() {
        assertThat(post("tools/list", null, "")).contains("\"tools\":[]");
    }

    @Test
    void aCallToAuthorizeARepairChangesNothing() {
        RepairEstimateId id = new RepairEstimateId(UUID.randomUUID());
        estimates.save(
                RepairEstimate.submit(id, new ClaimId(UUID.randomUUID()), "Oficina Centro", Money.of("3200.00")));

        String answer = post(
                "tools/call",
                "authorizeRepair",
                ",\"name\":\"authorizeRepair\",\"arguments\":{\"estimateId\":\"" + id.value() + "\"}");

        assertThat(answer)
                .isEqualTo(
                        "{\"jsonrpc\":\"2.0\",\"id\":1,\"error\":{\"code\":-32602,\"message\":\"Unknown tool: authorizeRepair\"}}");
        assertThat(estimates.find(id).orElseThrow().status()).isInstanceOf(EstimateStatus.Open.class);
    }

    private String post(String method, @Nullable String name, String params) {
        String body = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"" + method + "\",\"params\":{\"_meta\":{"
                + "\"io.modelcontextprotocol/protocolVersion\":\"" + ClaimsServerTest.VERSION + "\","
                + "\"io.modelcontextprotocol/clientCapabilities\":{}}" + params + "}}";
        RestClient.RequestBodySpec post = RestClient.create()
                .post()
                .uri("http://localhost:" + port + "/mcp")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                .header("MCP-Protocol-Version", ClaimsServerTest.VERSION)
                .header("Mcp-Method", method)
                .header("Authorization", "Bearer " + assistance);
        if (name != null) {
            post.header("Mcp-Name", name);
        }
        return post.body(body).exchange((sent, response) -> String.valueOf(response.bodyTo(String.class)));
    }
}
