package br.com.aurora.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * The observability stack of lesson 16-04: the collector, Tempo, Prometheus and Grafana run only when asked for, each
 * on a pinned image. Only Grafana publishes a port, and only on the machine itself. The dev container knows where the
 * collector is, and does not turn the export on: the tests run there, and they read the spans in memory (lesson 16-03).
 */
class ObservabilityStackTest {

    private static final Path COMPOSE =
            Path.of("..").toAbsolutePath().normalize().resolve("compose.yaml");

    private static final List<String> STACK = List.of("otel-collector", "tempo", "prometheus", "grafana");

    @Test
    void theStackRunsOnlyInItsProfileOnPinnedImages() throws IOException {
        assertThat(section("services")).containsKeys(STACK.toArray(String[]::new));
        for (String name : STACK) {
            Map<String, Object> service = service(name);
            assertThat(service.get("profiles")).as(name).isEqualTo(List.of("observability"));
            assertThat((String) service.get("image")).as(name).matches(".+:v?\\d+\\.\\d+\\.\\d+");
        }
    }

    @Test
    void onlyGrafanaPublishesAPortAndOnlyOnTheMachineItself() throws IOException {
        for (String name : List.of("otel-collector", "tempo", "prometheus")) {
            assertThat(service(name)).as(name).doesNotContainKey("ports");
        }
        assertThat(service("grafana").get("ports")).isEqualTo(List.of("127.0.0.1:${GRAFANA_PORT:-3000}:3000"));
    }

    @Test
    void theDevContainerKnowsTheCollectorAndLeavesTheExportOff() throws IOException {
        Map<String, Object> environment = environmentOf("dev");

        assertThat(environment).containsEntry("AURORA_OTLP_URL", "http://otel-collector:4318");
        assertThat(environment).doesNotContainKey("AURORA_OTLP_EXPORT");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> environmentOf(String name) throws IOException {
        return (Map<String, Object>) service(name).getOrDefault("environment", Map.of());
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> service(String name) throws IOException {
        return (Map<String, Object>) section("services").get(name);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> section(String name) throws IOException {
        try (Reader compose = Files.newBufferedReader(COMPOSE)) {
            Map<String, Object> all = new Yaml().load(compose);
            return (Map<String, Object>) all.get(name);
        }
    }
}
