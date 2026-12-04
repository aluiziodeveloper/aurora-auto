package br.com.aurora.mcpsecurity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.aurora.mcpsecurity.testing.TestIssuer;
import java.util.concurrent.atomic.AtomicInteger;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;

/**
 * The scope of each tool (lesson 13-07): the server reads the name of what is asked in the Mcp-Name header, before the
 * tool runs, and a token without the scope of that name gets 403, with the scope it lacks. The other methods, as
 * tools/list, need a scope of this server.
 */
@SpringBootTest(
        classes = McpScopesTest.Server.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "spring.ai.mcp.server.name=aurora-test",
            "spring.ai.mcp.server.protocol=MODERN",
            "spring.ai.mcp.server.modern.request-state-secret=a-key-for-the-tests-with-32-bytes-or-more",
            "AURORA_MCP_RESOURCE=" + McpScopesTest.RESOURCE,
            "aurora.mcp.scopes.ping=test.ping",
            "aurora.mcp.scopes.pong=test.pong"
        })
class McpScopesTest {

    static final String RESOURCE = "http://test-server:8080/mcp";

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import(McpResourceServer.class)
    static class Server {

        @Bean
        Tools tools() {
            return new Tools();
        }
    }

    static class Tools {

        final AtomicInteger pongs = new AtomicInteger();

        @McpTool(name = "ping", description = "Answers pong.")
        public String ping() {
            return "pong";
        }

        @McpTool(name = "pong", description = "Answers ping.")
        public String pong() {
            pongs.incrementAndGet();
            return "ping";
        }
    }

    @DynamicPropertySource
    static void theIssuer(DynamicPropertyRegistry registry) {
        registry.add("AURORA_AUTH_ISSUER", TestIssuer::url);
    }

    @LocalServerPort
    int port;

    @Autowired
    Tools tools;

    @Test
    void aCallWithTheScopeOfTheToolIsServed() {
        Answer answer = call(TestIssuer.token("aurora-assistance", RESOURCE, "test.ping"), "ping", "ping");

        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.body()).contains("pong");
    }

    @Test
    void aCallWithoutTheScopeOfTheToolIsForbiddenWithTheScopeItNeeds() {
        Answer answer = call(TestIssuer.token("aurora-assistance", RESOURCE, "test.pong"), "ping", "ping");

        assertThat(answer.status()).isEqualTo(403);
        assertThat(answer.wwwAuthenticate())
                .contains("error=\"insufficient_scope\"")
                .contains("scope=\"test.ping\"");
    }

    // The shop of 13-06: a token for this server, with a scope of another one, listed the catalog.
    @Test
    void theCatalogNeedsAScopeOfThisServer() {
        String ofAnotherServer = TestIssuer.token("oficina-centro", RESOURCE, "inspection.status.read");
        String ofThisServer = TestIssuer.token("aurora-assistance", RESOURCE, "test.pong");

        assertThat(list(ofAnotherServer).status()).isEqualTo(403);
        assertThat(list(ofThisServer).status()).isEqualTo(200);
    }

    // A name nobody wrote a scope for is a tool nobody decided who calls: refused.
    @Test
    void aNameWithNoScopeIsForbidden() {
        Answer answer = call(TestIssuer.token("aurora-assistance", RESOURCE, "test.ping", "test.pong"), "echo", "echo");

        assertThat(answer.status()).isEqualTo(403);
    }

    // The scope is checked by the header; the body names the tool that runs. The SDK refuses a header that is not the
    // name in the body (lesson 10-05, -32020), and the tool does not run.
    @Test
    void aHeaderThatLiesAboutTheBodyRunsNothing() {
        int before = tools.pongs.get();

        Answer answer = call(TestIssuer.token("aurora-assistance", RESOURCE, "test.ping"), "ping", "pong");

        assertThat(answer.body()).contains("-32020");
        assertThat(tools.pongs.get()).isEqualTo(before);
    }

    @Test
    void withNoScopesTheServerDoesNotStart() {
        assertThatThrownBy(() -> new SpringApplicationBuilder(Server.class)
                        .run(
                                "--server.port=0",
                                "--spring.ai.mcp.server.name=aurora-test",
                                "--spring.ai.mcp.server.protocol=MODERN",
                                "--spring.ai.mcp.server.modern.request-state-secret=a-key-for-the-tests-with-32-bytes-or-more",
                                "--AURORA_AUTH_ISSUER=" + TestIssuer.url(),
                                "--AURORA_MCP_RESOURCE=" + RESOURCE)
                        .close())
                .rootCause()
                .hasMessageContaining("aurora.mcp.scopes");
    }

    record Answer(int status, @Nullable String wwwAuthenticate, String body) {}

    private Answer list(String token) {
        return post(token, "tools/list", null, "{" + META + "}");
    }

    private Answer call(String token, String nameInTheHeader, String nameInTheBody) {
        return post(
                token,
                "tools/call",
                nameInTheHeader,
                "{" + META + ",\"name\":\"" + nameInTheBody + "\",\"arguments\":{}}");
    }

    private Answer post(String token, String method, @Nullable String name, String params) {
        RestClient.RequestBodySpec post = RestClient.create()
                .post()
                .uri("http://localhost:" + port + "/mcp")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                .header("MCP-Protocol-Version", "2026-07-28")
                .header("Mcp-Method", method)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        if (name != null) {
            post.header("Mcp-Name", name);
        }
        String body = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"" + method + "\",\"params\":" + params + "}";
        return post.body(body)
                .exchange((request, response) -> new Answer(
                        response.getStatusCode().value(),
                        response.getHeaders().getFirst(HttpHeaders.WWW_AUTHENTICATE),
                        new String(response.getBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)));
    }

    static final String META = "\"_meta\":{\"io.modelcontextprotocol/protocolVersion\":\"2026-07-28\","
            + "\"io.modelcontextprotocol/clientCapabilities\":{}}";
}
