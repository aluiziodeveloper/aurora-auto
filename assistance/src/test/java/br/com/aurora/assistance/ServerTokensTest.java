package br.com.aurora.assistance;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.mcpsecurity.testing.TestIssuer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.mcp.modern.client.SyncModernMcpConnection;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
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

    // Lesson 14-10 (T20): in the conversation of a policyholder, the channel puts their token in the security context,
    // and the assistant trades it, for each server, for one in their name (RFC 8693): their policy, and the assistant
    // as the actor. It never passes their token on (14-09).
    @Test
    void inTheConversationOfAPolicyholderEachServerGetsATokenInTheirName() {
        String maria = TestIssuer.policyholder("maria", "AUR-2026-000123", "http://assistance:8080");
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken(
                        new OAuth2AccessToken(
                                OAuth2AccessToken.TokenType.BEARER,
                                maria,
                                Instant.now(),
                                Instant.now().plusSeconds(300)),
                        null));
        try {
            JsonNode claims = claimsSentTo("aurora-policy", policyServerAuthorizations);

            assertThat(claims.path("sub").asString()).isEqualTo("maria");
            assertThat(claims.path("aud").asString()).isEqualTo(resourceOf("aurora-policy"));
            assertThat(claims.path("policy_number").asString()).isEqualTo("AUR-2026-000123");
            assertThat(claims.path("act").path("sub").asString()).isEqualTo("aurora-assistance");
            assertThat(policyServerAuthorizations.received()).doesNotContain("Bearer " + maria);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    // Who the token is for, to whom, and what it may: sub, aud and scope of the token the server received.
    private String tokenSentTo(String connection, ReceivedAuthorizations server) {
        JsonNode claims = claimsSentTo(connection, server);
        return claims.path("sub").asString() + " " + claims.path("aud").asString() + " " + claims.path("scope");
    }

    private JsonNode claimsSentTo(String connection, ReceivedAuthorizations server) {
        server.clear();
        listTheToolsOf(connection);
        String authorization = server.received().getLast();
        assertThat(authorization).startsWith("Bearer ");
        String payload = authorization.substring("Bearer ".length()).split("\\.")[1];
        return json.readTree(new String(Base64.getUrlDecoder().decode(payload), StandardCharsets.UTF_8));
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
