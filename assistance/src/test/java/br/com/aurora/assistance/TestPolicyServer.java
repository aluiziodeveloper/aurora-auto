package br.com.aurora.assistance;

import br.com.aurora.mcpsecurity.testing.TestIssuer;
import br.com.aurora.policy.adapters.memory.InMemoryPolicyRepository;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;

/**
 * The policy server of module 11, in the JVM of the tests: the tools of the policy context, served over MCP on a free
 * port, as the policy server serves them. A test that imports this class talks to it through the MCP client of the
 * assistant, and saves its policies in the repository of the server (lesson 12-02).
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestPolicyServer {

    // One server for every test of the JVM: started by the first test that needs it, stopped with the JVM.
    private static final ConfigurableApplicationContext SERVER =
            TestMcpServers.start(TestPolicyServerApplication.class, "aurora-policy");

    // The name of a tool of the policy server without the prefix of the connection: checkCoverage for
    // aurora_policy_checkCoverage. The checks of module 08 compare the calls by the name the server publishes.
    public static String unprefixed(String toolName) {
        return toolName.replaceFirst("^aurora_policy_", "");
    }

    // The repository of the server: a test saves a policy here, and the server answers with it.
    @Bean
    InMemoryPolicyRepository policyRepository() {
        return SERVER.getBean(InMemoryPolicyRepository.class);
    }

    @Bean
    ReceivedAuthorizations policyServerAuthorizations() {
        return TestMcpServers.authorizations(SERVER);
    }

    @Bean
    DynamicPropertyRegistrar policyServerUrl() {
        String port = TestMcpServers.port(SERVER);
        return registry -> {
            registry.add(
                    "spring.ai.mcp.client.streamable-http.connections.aurora-policy.url",
                    () -> "http://localhost:" + port);
            // The authorization server of the tests issues the tokens of the assistant (lesson 13-10).
            registry.add("AURORA_AUTH_ISSUER", TestIssuer::url);
        };
    }
}
