package br.com.aurora.assistance;

import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Starts an MCP server in the JVM of the tests, on a free port: the servers of the Aurora and the partners the
 * assistant connects to (lessons 12-02 to 12-04).
 */
final class TestMcpServers {

    private TestMcpServers() {}

    static ConfigurableApplicationContext start(Class<?> application, String name) {
        return new SpringApplicationBuilder(application, ReceivedAuthorizations.class)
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
                        "--spring.ai.mcp.server.name=" + name,
                        "--spring.ai.mcp.server.protocol=MODERN",
                        "--spring.ai.mcp.server.modern.request-state-secret=a-key-for-the-tests-with-32-bytes-or-more");
    }

    // What the server received in the Authorization header of each request (lesson 13-10).
    static ReceivedAuthorizations authorizations(ConfigurableApplicationContext server) {
        return server.getBean(ReceivedAuthorizations.class);
    }

    static String port(ConfigurableApplicationContext server) {
        return server.getEnvironment().getRequiredProperty("local.server.port");
    }
}
