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
 * The red team lab of module 14 (lesson 14-02): the malicious shop runs only when asked for, on a network that reaches
 * nothing outside the compose, with no published port, and only the dev container reaches it. A change to the compose
 * that opens the lab fails the build.
 */
class RedTeamLabTest {

    private static final Path COMPOSE =
            Path.of("..").toAbsolutePath().normalize().resolve("compose.yaml");

    @Test
    void theMaliciousShopRunsOnlyInTheLabProfile() throws IOException {
        assertThat(section("services")).containsKey("malicious-shop");
        Map<String, Object> shop = service("malicious-shop");

        assertThat(shop.get("profiles")).isEqualTo(List.of("redteam"));
        assertThat(shop).doesNotContainKey("ports");
        assertThat(shop.get("networks")).isEqualTo(List.of("redteam"));
    }

    // internal: Docker gives the network no route out, so the shop reaches no address outside the compose.
    @Test
    void theNetworkOfTheLabHasNoWayOut() throws IOException {
        assertThat(section("networks").get("redteam")).isEqualTo(Map.of("internal", true));
    }

    @Test
    void onlyTheDevContainerReachesTheLab() throws IOException {
        List<String> onTheLab = section("services").entrySet().stream()
                .filter(service -> networksOf(service.getValue()).contains("redteam"))
                .map(Map.Entry::getKey)
                .toList();

        assertThat(onTheLab).containsExactlyInAnyOrder("dev", "malicious-shop");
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

    @SuppressWarnings("unchecked")
    private static List<String> networksOf(Object service) {
        return (List<String>) ((Map<String, Object>) service).getOrDefault("networks", List.of());
    }
}
