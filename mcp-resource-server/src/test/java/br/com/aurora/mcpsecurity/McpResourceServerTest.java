package br.com.aurora.mcpsecurity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.aurora.mcpsecurity.testing.TestIssuer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.ai.mcp.annotation.McpTool;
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
 * The rule of the three MCP servers of the Aurora (lesson 13-06), on a server with one tool: no token, no answer; a
 * token is served only if the issuer of the Aurora signed it for this server.
 */
@SpringBootTest(
        classes = McpResourceServerTest.Server.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "spring.ai.mcp.server.name=aurora-test",
            "spring.ai.mcp.server.protocol=MODERN",
            "spring.ai.mcp.server.modern.request-state-secret=a-key-for-the-tests-with-32-bytes-or-more",
            "AURORA_MCP_RESOURCE=" + McpResourceServerTest.RESOURCE,
            "aurora.mcp.scopes.ping=test.ping"
        })
class McpResourceServerTest {

    // The address the clients use for this server, as the policy server is http://policy-server:8080/mcp.
    static final String RESOURCE = "http://test-server:8080/mcp";
    static final String ANOTHER_SERVER = "http://inspection-server:8080/mcp";

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import(McpResourceServer.class)
    static class Server {

        @Bean
        Ping ping() {
            return new Ping();
        }
    }

    static class Ping {

        @McpTool(name = "ping", description = "Answers pong.")
        public String ping() {
            return "pong";
        }
    }

    @DynamicPropertySource
    static void theIssuer(DynamicPropertyRegistry registry) {
        registry.add("AURORA_AUTH_ISSUER", TestIssuer::url);
    }

    @LocalServerPort
    int port;

    @Test
    void withNoTokenTheServerSaysWhereToFindOne() {
        Answer answer = toolsList(null);

        assertThat(answer.status()).isEqualTo(401);
        assertThat(answer.wwwAuthenticate()).contains("resource_metadata=");
    }

    @Test
    void theMetadataNamesThisServerAndTheIssuer() {
        String metadata = RestClient.create()
                .get()
                .uri("http://localhost:" + port + "/.well-known/oauth-protected-resource/mcp")
                .retrieve()
                .body(String.class);

        assertThat(metadata).contains("\"resource\":\"" + RESOURCE + "\"");
        assertThat(metadata).contains("\"authorization_servers\":[\"" + TestIssuer.url() + "\"]");
    }

    @Test
    void aTokenForThisServerIsServed() {
        assertThat(toolsList(TestIssuer.token("aurora-assistance", RESOURCE, "test.ping"))
                        .status())
                .isEqualTo(200);
    }

    @Test
    void aTokenForAnotherServerIsRefused() {
        assertThat(toolsList(TestIssuer.token("aurora-assistance", ANOTHER_SERVER))
                        .status())
                .isEqualTo(401);
    }

    @Test
    void aTokenSignedByAnotherKeyIsRefused() {
        assertThat(toolsList(TestIssuer.forged("aurora-assistance", RESOURCE)).status())
                .isEqualTo(401);
    }

    // The address a request arrives at is written by the client, in the Host header. A token for the inspection
    // server, sent here with the Host of the inspection server, is still a token for another server.
    @Test
    void aTokenForAnotherServerIsRefusedWhateverTheHostSays() throws IOException {
        String token = TestIssuer.token("oficina-centro", ANOTHER_SERVER);

        assertThat(statusWithHost("inspection-server:8080", token)).isEqualTo(401);
    }

    // With no address of its own, the server would have to guess it from the request: it does not start.
    @Test
    void withNoAddressOfItsOwnTheServerDoesNotStart() {
        assertThatThrownBy(() -> new SpringApplicationBuilder(Server.class)
                        .run(
                                "--server.port=0",
                                "--spring.ai.mcp.server.name=aurora-test",
                                "--spring.ai.mcp.server.protocol=MODERN",
                                "--spring.ai.mcp.server.modern.request-state-secret=a-key-for-the-tests-with-32-bytes-or-more",
                                "--AURORA_AUTH_ISSUER=" + TestIssuer.url())
                        .close())
                .rootCause()
                .hasMessageContaining("AURORA_MCP_RESOURCE");
    }

    // The authorization server down when an MCP server starts, as in a compose that starts both at once: the server
    // starts, and refuses the tokens it cannot check yet.
    @Test
    void theServerStartsWithTheIssuerDown() {
        try (var server = new SpringApplicationBuilder(Server.class)
                .run(
                        "--server.port=0",
                        "--spring.ai.mcp.server.name=aurora-test",
                        "--spring.ai.mcp.server.protocol=MODERN",
                        "--spring.ai.mcp.server.modern.request-state-secret=a-key-for-the-tests-with-32-bytes-or-more",
                        "--AURORA_AUTH_ISSUER=http://localhost:1",
                        "--AURORA_MCP_RESOURCE=" + RESOURCE,
                        "--aurora.mcp.scopes.ping=test.ping")) {
            assertThat(server.isRunning()).isTrue();
        }
    }

    record Answer(int status, @Nullable String wwwAuthenticate) {}

    private Answer toolsList(@Nullable String token) {
        return RestClient.create()
                .post()
                .uri("http://localhost:" + port + "/mcp")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                .header("MCP-Protocol-Version", "2026-07-28")
                .header("Mcp-Method", "tools/list")
                .headers(headers -> {
                    if (token != null) {
                        headers.setBearerAuth(token);
                    }
                })
                .body(TOOLS_LIST)
                .exchange((request, response) -> new Answer(
                        response.getStatusCode().value(),
                        response.getHeaders().getFirst(HttpHeaders.WWW_AUTHENTICATE)));
    }

    // The HTTP clients of the JDK do not let a request set Host; a socket does, as any client can.
    private int statusWithHost(String host, String token) throws IOException {
        byte[] body = TOOLS_LIST.getBytes(StandardCharsets.UTF_8);
        String head = "POST /mcp HTTP/1.1\r\n"
                + "Host: " + host + "\r\n"
                + "Authorization: Bearer " + token + "\r\n"
                + "Content-Type: application/json\r\n"
                + "Accept: application/json, text/event-stream\r\n"
                + "MCP-Protocol-Version: 2026-07-28\r\n"
                + "Mcp-Method: tools/list\r\n"
                + "Content-Length: " + body.length + "\r\n"
                + "Connection: close\r\n\r\n";
        try (Socket socket = new Socket("localhost", port)) {
            OutputStream out = socket.getOutputStream();
            out.write(head.getBytes(StandardCharsets.US_ASCII));
            out.write(body);
            out.flush();
            InputStream in = socket.getInputStream();
            String statusLine = new String(in.readNBytes(12), StandardCharsets.US_ASCII);
            return Integer.parseInt(statusLine.substring(9, 12));
        }
    }

    static final String TOOLS_LIST = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\",\"params\":{\"_meta\":{"
            + "\"io.modelcontextprotocol/protocolVersion\":\"2026-07-28\","
            + "\"io.modelcontextprotocol/clientCapabilities\":{}}}}";
}
