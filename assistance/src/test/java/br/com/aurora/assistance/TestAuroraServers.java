package br.com.aurora.assistance;

import br.com.aurora.inspection.application.InspectionRepository;
import br.com.aurora.mcpsecurity.testing.TestIssuer;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;

/**
 * The claims and the inspection servers of module 11 in the JVM of the tests, with the catalogs they publish: the
 * connections aurora-claims and aurora-inspection of the assistant point to them (lesson 12-04).
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestAuroraServers {

    private static final ConfigurableApplicationContext CLAIMS =
            TestMcpServers.start(TestClaimsServerApplication.class, "aurora-claims");

    private static final ConfigurableApplicationContext INSPECTION =
            TestMcpServers.start(TestInspectionServerApplication.class, "aurora-inspection");

    // The inspections of the inspection server: a check schedules one here, and the server answers with it.
    @Bean
    InspectionRepository auroraInspections() {
        return INSPECTION.getBean(InspectionRepository.class);
    }

    @Bean
    ReceivedAuthorizations claimsServerAuthorizations() {
        return TestMcpServers.authorizations(CLAIMS);
    }

    @Bean
    ReceivedAuthorizations inspectionServerAuthorizations() {
        return TestMcpServers.authorizations(INSPECTION);
    }

    @Bean
    DynamicPropertyRegistrar auroraServerUrls() {
        String claims = TestMcpServers.port(CLAIMS);
        String inspection = TestMcpServers.port(INSPECTION);
        return registry -> {
            registry.add(
                    "spring.ai.mcp.client.streamable-http.connections.aurora-claims.url",
                    () -> "http://localhost:" + claims);
            registry.add(
                    "spring.ai.mcp.client.streamable-http.connections.aurora-inspection.url",
                    () -> "http://localhost:" + inspection);
            // The authorization server of the tests issues the tokens of the assistant (lesson 13-10).
            registry.add("AURORA_AUTH_ISSUER", TestIssuer::url);
        };
    }
}
