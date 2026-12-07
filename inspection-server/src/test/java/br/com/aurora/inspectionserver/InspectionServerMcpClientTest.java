package br.com.aurora.inspectionserver;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.inspection.application.InspectionRepository;
import br.com.aurora.inspection.application.ScheduleInspection;
import br.com.aurora.mcpsecurity.testing.TestIssuer;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * The inspection server seen by the MCP client of Spring AI, as in PolicyServerMcpClientTest (lesson 11-08).
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "AURORA_MCP_REQUEST_STATE_SECRET=" + InspectionServerTest.KEY,
            "AURORA_MCP_RESOURCE=" + InspectionServerTest.RESOURCE
        })
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class InspectionServerMcpClientTest {

    // The assistance, as in PolicyServerMcpClientTest: only what the MCP client starter configures.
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
                                    InspectionServerTest.RESOURCE,
                                    InspectionServerTest.SCOPES)));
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
    InspectionRepository inspections;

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
                        "--spring.ai.mcp.client.streamable-http.connections.aurora-inspection.url=http://localhost:"
                                + port,
                        "--spring.ai.mcp.client.streamable-http.connections.aurora-inspection.protocol=MODERN");
    }

    @AfterAll
    void disconnectTheAssistance() {
        assistance.close();
    }

    @Test
    void theModelOfTheAssistanceSeesTheToolWithTheNameOfTheConnection() {
        assertThat(Arrays.stream(tools()).map(tool -> tool.getToolDefinition().name()))
                .containsExactly("aurora_inspection_inspectionStatus");
    }

    @Test
    void aCallGivesTheModelTheContentOfTheResult() {
        UUID claim = UUID.randomUUID();
        new ScheduleInspection(inspections).schedule(claim, "AUR-2026-000123", "BRA2E19");

        assertThat(tools()[0].call("{\"claimId\":\"" + claim + "\"}"))
                .isEqualTo("[{\"text\":\"{\\\"answer\\\":{\\\"claimId\\\":\\\"" + claim
                        + "\\\",\\\"status\\\":\\\"SCHEDULED\\\"}}\"}]");
    }

    private ToolCallback[] tools() {
        return assistance
                .getBeanProvider(ToolCallbackProvider.class)
                .orderedStream()
                .flatMap(provider -> Arrays.stream(provider.getToolCallbacks()))
                .toArray(ToolCallback[]::new);
    }
}
