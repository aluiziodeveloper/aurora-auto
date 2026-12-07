package br.com.aurora.policyserver;

import static org.assertj.core.api.Assertions.assertThat;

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
import br.com.aurora.shared.domain.Money;
import io.modelcontextprotocol.modern.McpSchema.Role;
import io.modelcontextprotocol.modern.McpSchema.TextContent;
import io.modelcontextprotocol.modern.McpSchema.TextResourceContents;
import io.modelcontextprotocol.modern.client.McpSyncClient;
import io.modelcontextprotocol.modern.client.transport.McpHttpRequestCustomizer;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.ai.mcp.modern.client.SyncModernMcpConnection;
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
import org.springframework.core.ResolvableType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * The policy server seen by a real MCP client: the one of Spring AI, configured as the assistance will be in module 12.
 * The hand-made requests of PolicyServerTest check the protocol; these check what the assistance and its model get.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "AURORA_MCP_REQUEST_STATE_SECRET=" + PolicyServerTest.KEY,
            "AURORA_MCP_RESOURCE=" + PolicyServerTest.RESOURCE
        })
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PolicyServerMcpClientTest {

    // The assistance: no component of its own, only what the MCP client starter configures. Not a @Configuration,
    // or @SpringBootTest would take it as the configuration of the server.
    @EnableAutoConfiguration
    static class Assistance {

        // A token in every request, as the assistance asks for it from the authorization server: in the name of Maria,
        // the policyholder of the conversation, since lesson 14-10.
        @Bean
        McpHttpRequestCustomizer bearerToken() {
            return McpHttpRequestCustomizer.fromSync((request, headers, context) -> headers.set(
                    "Authorization",
                    "Bearer "
                            + TestIssuer.onBehalf(
                                    "maria",
                                    "AUR-2026-000123",
                                    "aurora-assistance",
                                    PolicyServerTest.RESOURCE,
                                    PolicyServerTest.SCOPES)));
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
    InMemoryPolicyRepository policies;

    ConfigurableApplicationContext assistance;

    // One connection, with the modern protocol written: the default of a Spring AI 2.1 connection is the legacy one
    // (ADR 0009, decision 5). The MCP server starter is on this classpath too, and is turned off for the client.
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
                        "--spring.ai.mcp.client.streamable-http.connections.aurora-policy.url=http://localhost:" + port,
                        "--spring.ai.mcp.client.streamable-http.connections.aurora-policy.protocol=MODERN");
    }

    @AfterAll
    void disconnectTheAssistance() {
        assistance.close();
    }

    // The data comes as in the other tests: saved in the repository of the server, which lives in this JVM.
    @BeforeEach
    void aPolicyWithGlass() {
        policies.save(new Policy(
                PolicyNumber.parse("AUR-2026-000123"),
                LicensePlate.parse("BRA2E19"),
                new CoveragePeriod(
                        LocalDate.now(ZoneOffset.UTC).minusMonths(6),
                        LocalDate.now(ZoneOffset.UTC).plusMonths(6)),
                AdjustmentFactor.of("1.00"),
                Coverages.of(List.of(new Coverage(CoverageType.GLASS, new Deductible(Money.of("500.00")))))));
    }

    // The model gets the tools with the name of the connection in front: that is the name it calls (lesson 12-04).
    @Test
    void theModelOfTheAssistanceSeesTheToolsWithTheNameOfTheConnection() {
        assertThat(Arrays.stream(tools()).map(tool -> tool.getToolDefinition().name()))
                .containsExactlyInAnyOrder("aurora_policy_checkCoverage", "aurora_policy_listCoverages");
    }

    // What the model reads after a call: the content list of the result, with the JSON of the tool as text inside.
    @Test
    void aCallGivesTheModelTheContentOfTheResult() {
        ToolCallback checkCoverage = Arrays.stream(tools())
                .filter(tool -> tool.getToolDefinition().name().equals("aurora_policy_checkCoverage"))
                .findFirst()
                .orElseThrow();

        assertThat(checkCoverage.call("{\"policyNumber\":\"AUR-2026-000123\",\"coverage\":\"GLASS\"}"))
                .isEqualTo(
                        "[{\"text\":\"{\\\"answer\\\":{\\\"policyNumber\\\":\\\"AUR-2026-000123\\\","
                                + "\\\"coverage\\\":\\\"GLASS\\\",\\\"status\\\":\\\"COVERED\\\",\\\"deductible\\\":500.00}}\"}]");
    }

    // The resource and the prompt are asked by the code of the assistance, through the client of the connection, and
    // never reach the model as tools (ADR 0009, decision 4).
    @Test
    void theCodeOfTheAssistanceReadsTheSummaryAndGetsThePrompt() {
        McpSyncClient client = connection().client();

        TextResourceContents summary = (TextResourceContents) client.resource("aurora://policies/AUR-2026-000123")
                .read()
                .contents()
                .get(0);
        var prompt = client.prompt("myCoverages")
                .arguments(Map.of("policyNumber", "AUR-2026-000123"))
                .get()
                .messages()
                .get(0);

        assertThat(summary.text()).endsWith("Coberturas hoje: vidros, com franquia de R$ 500,00.");
        assertThat(prompt.role()).isEqualTo(Role.USER);
        assertThat(((TextContent) prompt.content()).text())
                .isEqualTo(
                        "Quais coberturas a minha apólice AUR-2026-000123 tem hoje, e qual é a franquia de cada uma?");
    }

    private ToolCallback[] tools() {
        return assistance
                .getBeanProvider(ToolCallbackProvider.class)
                .orderedStream()
                .flatMap(provider -> Arrays.stream(provider.getToolCallbacks()))
                .toArray(ToolCallback[]::new);
    }

    private SyncModernMcpConnection connection() {
        List<SyncModernMcpConnection> connections = assistance
                .<List<SyncModernMcpConnection>>getBeanProvider(
                        ResolvableType.forClassWithGenerics(List.class, SyncModernMcpConnection.class))
                .getObject();
        assertThat(connections).hasSize(1);
        return connections.get(0);
    }
}
