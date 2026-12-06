package br.com.aurora.mcpsecurity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import br.com.aurora.mcpsecurity.testing.TestIssuer;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;

/**
 * RN13 and T07 on the MCP servers (lesson 16-07): each call the server serves is in its audit trail, a table of its
 * database. Who, as the token says, and for whom it acts; what, the name of the tool; when; with which scopes; and the
 * result, the status of the answer. The line is written before the tool runs, so a call that never ends is still in the
 * trail. Never the arguments, which carry what the policyholder wrote (RNF03).
 */
@SpringBootTest(
        classes = McpAuditTrailTest.Server.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "spring.ai.mcp.server.name=aurora-test",
            "spring.ai.mcp.server.protocol=MODERN",
            "spring.ai.mcp.server.modern.request-state-secret=a-key-for-the-tests-with-32-bytes-or-more",
            "AURORA_MCP_RESOURCE=" + McpAuditTrailTest.RESOURCE,
            "aurora.mcp.scopes.ping=test.ping",
            "aurora.mcp.scopes.lookUp=test.ping"
        })
class McpAuditTrailTest {

    static final String RESOURCE = "http://test-server:8080/mcp";

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import(McpResourceServer.class)
    static class Server {

        @Bean
        Tools tools(JdbcClient database) {
            return new Tools(database);
        }
    }

    // A server with no tool, for the start with no database.
    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import(McpResourceServer.class)
    static class Bare {}

    static class Tools {

        private final JdbcClient database;

        // What the trail had while lookUp ran: the calls with no result yet.
        static final List<Map<String, Object>> RUNNING = new CopyOnWriteArrayList<>();

        Tools(JdbcClient database) {
            this.database = database;
        }

        @McpTool(name = "ping", description = "Answers pong.")
        public String ping() {
            return "pong";
        }

        @McpTool(name = "lookUp", description = "Looks up a policy.")
        public String lookUp(String policyNumber) {
            RUNNING.addAll(database.sql("SELECT name, status FROM mcp_call WHERE status IS NULL")
                    .query()
                    .listOfRows());
            return "found";
        }
    }

    @DynamicPropertySource
    static void theIssuer(DynamicPropertyRegistry registry) {
        registry.add("AURORA_AUTH_ISSUER", TestIssuer::url);
    }

    @LocalServerPort
    int port;

    @Autowired
    JdbcClient database;

    @BeforeEach
    void anEmptyTrail() {
        database.sql("DELETE FROM mcp_call").update();
        Tools.RUNNING.clear();
    }

    @Test
    void aCallIsInTheTrailWithWhoWhatWhenTheScopesAndTheResult() {
        int status = call(TestIssuer.token("aurora-adjuster", RESOURCE, "test.ping"), "ping", "{}");

        assertThat(status).isEqualTo(200);
        assertThat(trailOnceAnswered()).singleElement().satisfies(line -> {
            assertThat(line)
                    .containsEntry("SERVER", "aurora-test")
                    .containsEntry("METHOD", "tools/call")
                    .containsEntry("NAME", "ping")
                    .containsEntry("SUBJECT", "aurora-adjuster")
                    .containsEntry("ACTOR", null)
                    .containsEntry("SCOPES", "test.ping")
                    .containsEntry("STATUS", 200);
            assertThat(line.get("CALLED_AT")).isNotNull();
        });
    }

    // Lesson 14-10: the assistance calls with a token in the name of the policyholder, and itself as the actor.
    @Test
    void aCallOnBehalfOfAPolicyholderNamesThePersonAndWhoActedForThem() {
        call(TestIssuer.onBehalf("maria", "AUR-2026-000123", "aurora-assistance", RESOURCE, "test.ping"), "ping", "{}");

        assertThat(trail())
                .singleElement()
                .satisfies(line ->
                        assertThat(line).containsEntry("SUBJECT", "maria").containsEntry("ACTOR", "aurora-assistance"));
    }

    // INC-16 and INC-15: a call that does not end, or a server that dies while the tool runs, leaves its line.
    @Test
    void aCallIsInTheTrailBeforeTheToolRuns() {
        call(
                TestIssuer.token("aurora-adjuster", RESOURCE, "test.ping"),
                "lookUp",
                "{\"policyNumber\":\"AUR-2026-000123\"}");

        assertThat(Tools.RUNNING)
                .singleElement()
                .satisfies(
                        line -> assertThat(line).containsEntry("NAME", "lookUp").containsEntry("STATUS", null));
        assertThat(trailOnceAnswered())
                .singleElement()
                .satisfies(line -> assertThat(line).containsEntry("STATUS", 200));
    }

    // RNF03: the arguments are in the request, not in the trail; and tools/list names no tool, so it is not a call.
    @Test
    void theTrailCarriesNoArgumentAndNoListing() {
        String token = TestIssuer.token("aurora-adjuster", RESOURCE, "test.ping");

        call(token, "lookUp", "{\"policyNumber\":\"AUR-2026-000123\"}");
        post(token, "tools/list", null, "{" + META + "}");

        assertThat(trail())
                .singleElement()
                .satisfies(line -> assertThat(line.values().toString()).doesNotContain("AUR-2026-000123"));
    }

    // A call the trail cannot record is a call nobody can answer for: with no database, no server.
    @Test
    void withNoDatabaseTheServerDoesNotStart() {
        assertThatThrownBy(() -> new SpringApplicationBuilder(Bare.class)
                        .run(
                                "--server.port=0",
                                "--spring.ai.mcp.server.name=aurora-test",
                                "--spring.ai.mcp.server.protocol=MODERN",
                                "--spring.ai.mcp.server.modern.request-state-secret=a-key-for-the-tests-with-32-bytes-or-more",
                                "--AURORA_AUTH_ISSUER=" + TestIssuer.url(),
                                "--AURORA_MCP_RESOURCE=" + RESOURCE,
                                "--aurora.mcp.scopes.ping=test.ping",
                                "--spring.autoconfigure.exclude="
                                        + "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration")
                        .close())
                .hasMessageContaining("mcpAuditTrail")
                .hasMessageContaining("javax.sql.DataSource");
    }

    // The status is written when the chain returns, which can be after the client has read the answer (lesson 16-08:
    // the CI of the next lesson caught the line with no status).
    private List<Map<String, Object>> trailOnceAnswered() {
        await().atMost(Duration.ofSeconds(5))
                .until(() -> trail().stream().allMatch(line -> line.get("STATUS") != null));
        return trail();
    }

    private List<Map<String, Object>> trail() {
        return database.sql("SELECT * FROM mcp_call ORDER BY id").query().listOfRows();
    }

    private int call(String token, String tool, String arguments) {
        return post(
                token, "tools/call", tool, "{" + META + ",\"name\":\"" + tool + "\",\"arguments\":" + arguments + "}");
    }

    private int post(String token, String method, @Nullable String name, String params) {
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
        return post.body(body).exchange((request, response) -> {
            response.getBody().readAllBytes();
            return response.getStatusCode().value();
        });
    }

    static final String META = "\"_meta\":{\"io.modelcontextprotocol/protocolVersion\":\"2026-07-28\","
            + "\"io.modelcontextprotocol/clientCapabilities\":{}}";
}
