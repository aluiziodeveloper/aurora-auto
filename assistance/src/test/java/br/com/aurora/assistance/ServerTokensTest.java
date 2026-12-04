package br.com.aurora.assistance;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.mcp.modern.client.SyncModernMcpConnection;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The assistant asks the authorization server for a token for each server of the Aurora, with the scopes of its work
 * there and the address of that server as the resource, and sends it on every request (lesson 13-10). The partners are
 * other companies: they never see a token of the Aurora.
 */
@SpringBootTest
@Import({TestPolicyServer.class, TestAuroraServers.class, TestPartners.class})
class ServerTokensTest {

    @Autowired
    List<SyncModernMcpConnection> connections;

    @Autowired
    Environment environment;

    @Autowired
    ReceivedAuthorizations policyServerAuthorizations;

    @Autowired
    ReceivedAuthorizations claimsServerAuthorizations;

    @Autowired
    ReceivedAuthorizations inspectionServerAuthorizations;

    @Autowired
    ReceivedAuthorizations repairShopAuthorizations;

    @Autowired
    ReceivedAuthorizations towAuthorizations;

    final JsonMapper json = JsonMapper.builder().build();

    @Test
    void eachServerOfTheAuroraGetsATokenForItself() {
        assertThat(tokenSentTo("aurora-policy", policyServerAuthorizations))
                .isEqualTo("aurora-assistance " + resourceOf("aurora-policy") + " [\"policy.coverage.read\"]");
        assertThat(tokenSentTo("aurora-claims", claimsServerAuthorizations))
                .isEqualTo("aurora-assistance " + resourceOf("aurora-claims") + " [\"claim.repair.authorize\"]");
        assertThat(tokenSentTo("aurora-inspection", inspectionServerAuthorizations))
                .isEqualTo("aurora-assistance " + resourceOf("aurora-inspection") + " [\"inspection.status.read\"]");
    }

    @Test
    void thePartnersGetNoToken() {
        repairShopAuthorizations.clear();
        towAuthorizations.clear();

        listTheToolsOf("repair-shop");
        listTheToolsOf("tow");

        assertThat(repairShopAuthorizations.received()).containsOnly("none");
        assertThat(towAuthorizations.received()).containsOnly("none");
    }

    // Who the token is for, to whom, and what it may: sub, aud and scope of the token the server received.
    private String tokenSentTo(String connection, ReceivedAuthorizations server) {
        server.clear();
        listTheToolsOf(connection);
        String authorization = server.received().getLast();
        assertThat(authorization).startsWith("Bearer ");
        String payload = authorization.substring("Bearer ".length()).split("\\.")[1];
        JsonNode claims = json.readTree(new String(Base64.getUrlDecoder().decode(payload), StandardCharsets.UTF_8));
        return claims.path("sub").asString() + " " + claims.path("aud").asString() + " " + claims.path("scope");
    }

    private void listTheToolsOf(String name) {
        connections.stream()
                .filter(connection -> connection.info().name().equals(name))
                .findFirst()
                .orElseThrow()
                .client()
                .listTools()
                .list();
    }

    // The address of a server as the assistant reaches it: the url of its connection and the endpoint, /mcp.
    private String resourceOf(String connection) {
        return environment.getRequiredProperty(
                        "spring.ai.mcp.client.streamable-http.connections." + connection + ".url")
                + "/mcp";
    }
}
