package br.com.aurora.inspectionserver;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.inspection.application.InspectionRepository;
import br.com.aurora.inspection.application.ScheduleInspection;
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

/**
 * The inspection server seen by the MCP client of Spring AI, as in PolicyServerMcpClientTest (lesson 11-08).
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "AURORA_MCP_REQUEST_STATE_SECRET=" + InspectionServerTest.KEY)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class InspectionServerMcpClientTest {

    // The assistance, as in PolicyServerMcpClientTest: only what the MCP client starter configures.
    @EnableAutoConfiguration
    static class Assistance {}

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
        new ScheduleInspection(inspections).schedule(claim, "BRA2E19");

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
