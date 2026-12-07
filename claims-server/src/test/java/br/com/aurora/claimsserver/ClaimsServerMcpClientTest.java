package br.com.aurora.claimsserver;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.claims.application.RepairEstimateRepository;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.RepairEstimate;
import br.com.aurora.claims.domain.RepairEstimateId;
import br.com.aurora.mcpsecurity.testing.TestIssuer;
import br.com.aurora.shared.domain.Money;
import io.modelcontextprotocol.modern.client.transport.McpHttpRequestCustomizer;
import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * The claims server seen by the MCP client of Spring AI, as in PolicyServerMcpClientTest (lesson 11-08).
 */
// RN12 (lesson 13-09): the tool that writes exists only with the profile writes.
@ActiveProfiles("writes")
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "AURORA_MCP_REQUEST_STATE_SECRET=" + ClaimsServerTest.KEY,
            "AURORA_MCP_RESOURCE=" + ClaimsServerTest.RESOURCE
        })
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ClaimsServerMcpClientTest {

    // The assistance, as in PolicyServerMcpClientTest: only what the MCP client starter configures.
    @EnableAutoConfiguration
    static class Assistance {

        // A token in every request, as the assistance will ask for it from the authorization server in 13-10.
        @Bean
        McpHttpRequestCustomizer bearerToken() {
            return McpHttpRequestCustomizer.fromSync((request, headers, context) -> headers.set(
                    "Authorization",
                    "Bearer "
                            + TestIssuer.token(
                                    "aurora-assistance", ClaimsServerTest.RESOURCE, ClaimsServerTest.SCOPES)));
        }
    }

    // The issuer of the tests, at an address known only when it starts (lesson 13-06).
    @DynamicPropertySource
    static void theIssuer(DynamicPropertyRegistry registry) {
        registry.add("AURORA_AUTH_ISSUER", TestIssuer::url);
    }

    @LocalServerPort
    int port;

    @Autowired
    RepairEstimateRepository estimates;

    ConfigurableApplicationContext assistance;

    @BeforeAll
    void connectTheAssistance() {
        assistance = new SpringApplicationBuilder(Assistance.class)
                .web(WebApplicationType.NONE)
                .run(
                        // The application.yaml on this classpath is the one of the server, with its key (lesson
                        // 18-03): the client reads no file, and everything it needs is here.
                        "--spring.config.name=the-assistance-of-the-test",
                        "--spring.ai.mcp.server.enabled=false",
                        "--spring.ai.mcp.client.name=aurora-assistance",
                        "--spring.ai.mcp.client.streamable-http.connections.aurora-claims.url=http://localhost:" + port,
                        "--spring.ai.mcp.client.streamable-http.connections.aurora-claims.protocol=MODERN");
    }

    @AfterAll
    void disconnectTheAssistance() {
        assistance.close();
    }

    @Test
    void theModelOfTheAssistanceSeesTheToolWithTheNameOfTheConnection() {
        assertThat(Arrays.stream(tools()).map(tool -> tool.getToolDefinition().name()))
                .containsExactly("aurora_claims_authorizeRepair");
    }

    @Test
    void aCallGivesTheModelTheContentOfTheResult() {
        UUID id = UUID.randomUUID();
        estimates.save(RepairEstimate.submit(
                new RepairEstimateId(id), new ClaimId(UUID.randomUUID()), "Oficina Centro", Money.of("3200.00")));

        assertThat(tools()[0].call("{\"estimateId\":\"" + id + "\"}"))
                .isEqualTo("[{\"text\":\"{\\\"answer\\\":{\\\"estimateId\\\":\\\"" + id
                        + "\\\",\\\"status\\\":\\\"AUTHORIZED\\\"}}\"}]");
    }

    private ToolCallback[] tools() {
        return assistance
                .getBeanProvider(ToolCallbackProvider.class)
                .orderedStream()
                .flatMap(provider -> Arrays.stream(provider.getToolCallbacks()))
                .toArray(ToolCallback[]::new);
    }
}
