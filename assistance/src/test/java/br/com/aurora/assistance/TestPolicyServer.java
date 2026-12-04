package br.com.aurora.assistance;

import br.com.aurora.policy.adapters.memory.InMemoryPolicyRepository;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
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
    private static final ConfigurableApplicationContext SERVER = start();

    private static ConfigurableApplicationContext start() {
        return new SpringApplicationBuilder(TestPolicyServerApplication.class)
                .web(WebApplicationType.SERVLET)
                .run(
                        "--server.port=0",
                        "--spring.main.banner-mode=off",
                        // The classpath and the configuration files are the ones of the assistant: here, the server
                        // is on, and the client and the models are off.
                        "--spring.ai.mcp.server.enabled=true",
                        "--spring.ai.mcp.client.enabled=false",
                        "--spring.ai.model.chat=none",
                        "--spring.ai.model.embedding=none",
                        "--spring.ai.mcp.server.name=aurora-policy",
                        "--spring.ai.mcp.server.protocol=MODERN",
                        "--spring.ai.mcp.server.modern.request-state-secret=a-key-for-the-tests-with-32-bytes-or-more");
    }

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
    DynamicPropertyRegistrar policyServerUrl() {
        String port = SERVER.getEnvironment().getRequiredProperty("local.server.port");
        return registry -> registry.add(
                "spring.ai.mcp.client.streamable-http.connections.aurora-policy.url", () -> "http://localhost:" + port);
    }
}
