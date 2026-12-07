package br.com.aurora.assistance;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lesson 18-06: what is running, for the person on call in an incident: the model, the version of each prompt and the
 * contract of the tools this build was evaluated with, in /actuator/info.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class VersionsInfoTest {

    @LocalServerPort
    int port;

    @Test
    void theInfoSaysWhichVersionsAreRunning() throws Exception {
        HttpResponse<String> response = HttpClient.newHttpClient()
                .send(
                        HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/actuator/info"))
                                .timeout(Duration.ofSeconds(20))
                                .build(),
                        HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        JsonNode versions = JsonMapper.shared().readTree(response.body()).path("versions");
        assertThat(versions.path("model").path("chat").asString()).isEqualTo("qwen3:8b");
        assertThat(versions.path("prompts").path("assistant").asString()).isEqualTo("assistant-system-v8.st");
        assertThat(versions.path("prompts").path("notice-agent").asString()).isEqualTo("notice-agent-v4.st");
        Map<String, String> tools = new TreeMap<>();
        versions.path("tools")
                .properties()
                .forEach(tool -> tools.put(tool.getKey(), tool.getValue().asString()));
        assertThat(tools).isEqualTo(AuroraToolContractTest.contract());
    }
}
