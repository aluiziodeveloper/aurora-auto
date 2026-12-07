package br.com.aurora.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * The whole system (lesson 18-09), compose.system.yaml: every application of the Aurora runs from its image, in
 * production, with nothing published, with the secrets required from outside the file, and only the gateway reaches the
 * partners. The rules the deploy of 18-09 checked standing, kept by the build.
 */
class SystemComposeTest {

    private static final Path ROOT = Path.of("..").toAbsolutePath().normalize();

    private static final Path SYSTEM = ROOT.resolve("compose.system.yaml");

    // A secret is the value of a variable whose name ends like these. It comes from the .env, never from the file, and
    // compose refuses to start without it: ${NAME:?...}.
    private static final Pattern SECRET_NAME = Pattern.compile(".*_(SECRET|PASSWORD)$");

    private static final Pattern REQUIRED = Pattern.compile("\\$\\{[A-Z_]+:\\?[^}]+}");

    // The applications of the Aurora: the modules with a @SpringBootApplication; the partners and the labs are not.
    static List<String> applications() throws IOException {
        try (Stream<Path> modules = Files.list(ROOT)) {
            return modules.filter(module -> Files.exists(module.resolve("pom.xml")))
                    .filter(SystemComposeTest::hasSpringBootApplication)
                    .map(module -> module.getFileName().toString())
                    .sorted()
                    .toList();
        }
    }

    @Test
    void everyApplicationOfTheAuroraHasAnExecutableJar() throws IOException {
        assertThat(applications()).isNotEmpty();
        for (String application : applications()) {
            assertThat(Files.readString(ROOT.resolve(application).resolve("pom.xml")))
                    .as("the spring-boot-maven-plugin in %s/pom.xml", application)
                    .contains("<artifactId>spring-boot-maven-plugin</artifactId>");
        }
    }

    @Test
    void everyApplicationOfTheAuroraRunsFromItsImage() throws IOException {
        String version = version();
        for (String application : applications()) {
            assertThat(services()).as("a service %s", application).containsKey(application);
            assertThat(service(application).get("image")).isEqualTo("aurora/" + application + ":" + version);
        }
    }

    @Test
    void nothingOfTheSystemIsPublished() throws IOException {
        assertThat(services()).isNotEmpty();
        for (String name : services().keySet()) {
            assertThat(service(name)).as(name).doesNotContainKey("ports");
        }
    }

    @Test
    void onlyTheGatewayReachesThePartners() throws IOException {
        List<String> onThePartners = services().entrySet().stream()
                .filter(service -> networksOf(service.getValue()).contains("repair-shop")
                        || networksOf(service.getValue()).contains("tow"))
                .map(Map.Entry::getKey)
                .toList();

        assertThat(onThePartners).containsExactly("partner-gateway");
    }

    @Test
    void theSecretsComeFromOutsideTheFileAndAreRequired() throws IOException {
        int secrets = 0;
        for (Map.Entry<String, Object> service : services().entrySet()) {
            for (Map.Entry<String, String> variable :
                    environment(service.getKey()).entrySet()) {
                // The database is the one of compose.yaml, with the password of the dev container (an open point).
                if (SECRET_NAME.matcher(variable.getKey()).matches()
                        && !variable.getKey().startsWith("SPRING_DATASOURCE")
                        && !variable.getKey().startsWith("AURORA_DATABASE")) {
                    secrets++;
                    assertThat(REQUIRED.matcher(variable.getValue()).find())
                            .as("%s of %s: %s", variable.getKey(), service.getKey(), variable.getValue())
                            .isTrue();
                }
            }
        }
        assertThat(secrets).isPositive();
    }

    @Test
    void theApplicationsRunInProduction() throws IOException {
        assertThat(environment("assistance")).containsEntry("SPRING_PROFILES_ACTIVE", "prod");
        assertThat(environment("partner-gateway")).containsEntry("SPRING_PROFILES_ACTIVE", "prod");
        // RN12 (lesson 13-09): authorizeRepair exists only where the claims server writes, and production is one.
        assertThat(environment("claims-server")).containsEntry("SPRING_PROFILES_ACTIVE", "writes");
    }

    private static boolean hasSpringBootApplication(Path module) {
        Path main = module.resolve("src/main/java");
        if (!Files.isDirectory(main)) {
            return false;
        }
        try (Stream<Path> files = Files.walk(main)) {
            return files.filter(file -> file.toString().endsWith(".java")).anyMatch(file -> {
                try {
                    return Files.readString(file).contains("@SpringBootApplication");
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            });
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String version() throws IOException {
        Matcher version = Pattern.compile("<artifactId>aurora-auto</artifactId>\\s*<version>([^<]+)</version>")
                .matcher(Files.readString(ROOT.resolve("pom.xml")));
        assertThat(version.find()).as("the version in the root pom").isTrue();
        return version.group(1);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> environment(String service) throws IOException {
        Object environment = service(service).get("environment");
        if (environment == null) {
            return Map.of();
        }
        Map<String, String> variables = new java.util.TreeMap<>();
        ((Map<String, Object>) environment).forEach((name, value) -> variables.put(name, String.valueOf(value)));
        return variables;
    }

    @SuppressWarnings("unchecked")
    private static List<String> networksOf(Object service) {
        Object networks = ((Map<String, Object>) service).get("networks");
        return networks == null ? List.of("default") : (List<String>) networks;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> service(String name) throws IOException {
        return (Map<String, Object>) services().get(name);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> services() throws IOException {
        if (!Files.exists(SYSTEM)) {
            return Map.of();
        }
        try (Reader compose = Files.newBufferedReader(SYSTEM)) {
            Map<String, Object> all = new Yaml().load(compose);
            return (Map<String, Object>) all.get("services");
        }
    }
}
