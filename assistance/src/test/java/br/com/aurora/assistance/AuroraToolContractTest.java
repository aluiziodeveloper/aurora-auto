package br.com.aurora.assistance;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.adapters.partners.PartnerToolCatalog;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.springframework.ai.mcp.modern.client.SyncModernMcpConnection;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * Lesson 18-06: the tools of the servers of the Aurora, as the servers publish them, are the ones of the contract,
 * aurora-tools.sha256: one SHA-256 of each definition, as for a partner (lesson 14-08). The description and the schema
 * of a tool are what the model reads: a change of a tool is a change of the contract in the same pull request, and the
 * contract is in assistance/src/main, where a change runs the Evals job (lesson 17-07).
 */
@SpringBootTest
@Import({TestPolicyServer.class, TestAuroraServers.class})
class AuroraToolContractTest {

    static final List<String> AURORA_SERVERS = List.of("aurora-policy", "aurora-claims", "aurora-inspection");

    @Autowired
    List<SyncModernMcpConnection> connections;

    // Each tool as <connection>/<name>, with the hash of its definition, as the servers publish them now.
    Map<String, String> published() {
        Map<String, String> tools = new TreeMap<>();
        for (SyncModernMcpConnection connection : connections) {
            String name = connection.info().name();
            if (AURORA_SERVERS.contains(name)) {
                connection
                        .client()
                        .listTools()
                        .skipCache()
                        .list()
                        .tools()
                        .forEach(tool -> tools.put(name + "/" + tool.name(), PartnerToolCatalog.hash(tool)));
            }
        }
        return tools;
    }

    // The contract, in the format of sha256sum: "<hash>  <connection>/<tool>" on each line.
    static Map<String, String> contract() throws IOException {
        Map<String, String> tools = new TreeMap<>();
        try (InputStream file = AuroraToolContractTest.class.getResourceAsStream("/aurora-tools.sha256")) {
            if (file == null) {
                return tools;
            }
            new String(file.readAllBytes(), StandardCharsets.UTF_8)
                    .lines()
                    .filter(line -> !line.isBlank() && !line.startsWith("#"))
                    .forEach(line -> tools.put(line.substring(66), line.substring(0, 64)));
        }
        return tools;
    }

    // A failure prints the published tools as lines of the contract: copying them is the new version, and the reason
    // goes in the pull request.
    @Test
    void theToolsOfTheAuroraAreTheOnesOfTheContract() throws IOException {
        Map<String, String> published = published();
        StringBuilder lines = new StringBuilder();
        published.forEach(
                (tool, hash) -> lines.append(hash).append("  ").append(tool).append('\n'));

        assertThat(published)
                .as("the tools of the Aurora as published:%n%s", lines)
                .isNotEmpty();
        assertThat(published)
                .as("the tools of the Aurora as published:%n%s", lines)
                .containsExactlyInAnyOrderEntriesOf(contract());
    }
}
