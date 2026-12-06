package br.com.oficinacentro;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.mcpsecurity.testing.TestIssuer;
import com.google.protobuf.util.JsonFormat;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.a2aproject.sdk.grpc.utils.ProtoUtils;
import org.a2aproject.sdk.spec.AgentCard;
import org.a2aproject.sdk.spec.HTTPAuthSecurityScheme;
import org.a2aproject.sdk.spec.SecurityRequirement;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Who may call the agent of the shop (lesson 15-14; D119, item 4). The card says how to authenticate; every other
 * request needs a token of the issuer of the Aurora, for this shop, with the scope of the revision; and each task is
 * read only by the client that created it. In lesson 15-11, anyone on the network read every task.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RepairShopAgentSecurityTest {

    static final String SHOP = "http://repair-shop:8080";
    static final String SCOPE = "repair-shop.estimate.revise";

    @DynamicPropertySource
    static void issuer(DynamicPropertyRegistry registry) {
        registry.add("oficina.a2a.issuer", TestIssuer::url);
    }

    @LocalServerPort
    int port;

    final HttpClient http = HttpClient.newHttpClient();
    final JsonMapper json = JsonMapper.builder().build();

    @Test
    void theCardSaysHowToAuthenticate() throws Exception {
        HttpResponse<String> card = call("GET", "/.well-known/agent-card.json", null, null);

        assertThat(card.statusCode()).isEqualTo(200);
        JsonNode scheme = json.readTree(card.body()).at("/securitySchemes/aurora/httpAuthSecurityScheme");
        assertThat(scheme.at("/scheme").asString()).isEqualTo("Bearer");
        assertThat(scheme.at("/description").asString()).contains(TestIssuer.url() + "/oauth2/token", SHOP, SCOPE);
    }

    // The card in the format of the protocol, as the client of the SDK reads it: the requirement names the scheme and
    // the scope. Served by the community controller as it came, the scopes went as a bare list, and the client of the
    // SDK 1.4.0 refused the card.
    @Test
    void theClientOfTheSdkReadsTheCard() throws Exception {
        org.a2aproject.sdk.grpc.AgentCard.Builder proto = org.a2aproject.sdk.grpc.AgentCard.newBuilder();
        JsonFormat.parser()
                .ignoringUnknownFields()
                .merge(call("GET", "/.well-known/agent-card.json", null, null).body(), proto);

        AgentCard card = ProtoUtils.FromProto.agentCard(proto);

        assertThat(card.securityRequirements())
                .singleElement()
                .extracting(SecurityRequirement::schemes)
                .isEqualTo(Map.of("aurora", List.of(SCOPE)));
        assertThat(card.securitySchemes()).extractingByKey("aurora").isInstanceOf(HTTPAuthSecurityScheme.class);
    }

    @Test
    void aRequestWithNoTokenIsRefused() throws Exception {
        assertThat(call("POST", "/", null, sendMessage()).statusCode()).isEqualTo(401);
    }

    // A token of the Aurora for one of its own servers does not open the shop (RFC 8707).
    @Test
    void aTokenForAnotherServerIsRefused() throws Exception {
        String token = TestIssuer.token("aurora-assistance", "http://aurora-claims:8080/mcp", SCOPE);

        assertThat(call("POST", "/", token, sendMessage()).statusCode()).isEqualTo(401);
    }

    @Test
    void aTokenWithoutTheScopeOfTheRevisionIsRefused() throws Exception {
        String token = TestIssuer.token("oficina-centro", SHOP, "inspection.status.read");

        assertThat(call("POST", "/", token, sendMessage()).statusCode()).isEqualTo(403);
    }

    @Test
    void aTaskIsReadOnlyByTheClientThatCreatedIt() throws Exception {
        String aurora = TestIssuer.token("aurora-assistance", SHOP, SCOPE);
        String other = TestIssuer.token("outra-seguradora", SHOP, SCOPE);
        String task = json.readTree(call("POST", "/", aurora, sendMessage()).body())
                .at("/result/task/id")
                .asString();

        JsonNode byAurora =
                json.readTree(call("POST", "/", aurora, getTask(task)).body());
        JsonNode byOther = json.readTree(call("POST", "/", other, getTask(task)).body());

        assertThat(byAurora.at("/result/status/state").asString()).isEqualTo("TASK_STATE_COMPLETED");
        assertThat(byOther.has("result")).isFalse();
        assertThat(byOther.at("/error/code").isMissingNode()).isFalse();
    }

    @Test
    void theListOfTasksOfAClientHasOnlyItsOwn() throws Exception {
        String aurora = TestIssuer.token("aurora-assistance", SHOP, SCOPE);
        String other = TestIssuer.token("outra-seguradora", SHOP, SCOPE);
        String task = json.readTree(call("POST", "/", aurora, sendMessage()).body())
                .at("/result/task/id")
                .asString();

        String listedToOther = call("POST", "/", other, listTasks()).body();

        assertThat(listedToOther).doesNotContain(task);
    }

    // The REST path of the community server: the same rule as the JSON-RPC one.
    @Test
    void theRestPathDoesNotShowATaskToAnotherClient() throws Exception {
        String aurora = TestIssuer.token("aurora-assistance", SHOP, SCOPE);
        String other = TestIssuer.token("outra-seguradora", SHOP, SCOPE);
        String task = json.readTree(call("POST", "/", aurora, sendMessage()).body())
                .at("/result/task/id")
                .asString();

        HttpResponse<String> byOther = call("GET", "/tasks/" + task, other, null);

        assertThat(byOther.body()).doesNotContain("Para-choque");
    }

    private Map<String, Object> sendMessage() {
        return rpc(
                "SendMessage",
                Map.of(
                        "message",
                        Map.of(
                                "role",
                                "ROLE_USER",
                                "messageId",
                                UUID.randomUUID().toString(),
                                "parts",
                                List.of(Map.of(
                                        "data",
                                        Map.of(
                                                "claimNumber",
                                                "SIN-2026-000777",
                                                "plate",
                                                "BRA2E19",
                                                "ceiling",
                                                "5000.00"))))));
    }

    private static Map<String, Object> getTask(String id) {
        return rpc("GetTask", Map.of("id", id));
    }

    private static Map<String, Object> listTasks() {
        return rpc("ListTasks", Map.of());
    }

    private static Map<String, Object> rpc(String method, Map<String, Object> params) {
        return Map.of("jsonrpc", "2.0", "id", 1, "method", method, "params", params);
    }

    private HttpResponse<String> call(
            String method, String path, @Nullable String token, @Nullable Map<String, Object> body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header("A2A-Version", "1.0")
                .method(
                        method,
                        body == null
                                ? HttpRequest.BodyPublishers.noBody()
                                : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
