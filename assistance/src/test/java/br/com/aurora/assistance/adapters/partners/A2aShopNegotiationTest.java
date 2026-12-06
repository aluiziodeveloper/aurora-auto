package br.com.aurora.assistance.adapters.partners;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.domain.ShopEstimate;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The agent of the shop over A2A, asked by the Aurora (lesson 15-13), against a JSON-RPC server that answers as the
 * agent of Oficina Centro answered in lesson 15-12: the task comes back WORKING, and the Aurora asks for it until it
 * ends, or until its own deadline. From lesson 15-14, the card says how to authenticate, in the shape the shop serves
 * it, and every call carries the token of the Aurora for the shop.
 */
class A2aShopNegotiationTest {

    static final String ITEMS = "[{\"amount\":\"1850.00\",\"description\":\"Para-choque dianteiro\"},"
            + "{\"amount\":\"920.00\",\"description\":\"Farol esquerdo\"},"
            + "{\"amount\":\"2040.00\",\"description\":\"Mão de obra de funilaria e pintura\"}]";

    final JsonMapper json = JsonMapper.builder().build();
    final List<JsonNode> requests = new CopyOnWriteArrayList<>();
    final AtomicInteger gets = new AtomicInteger();
    final List<String> authorizations = new CopyOnWriteArrayList<>();
    HttpServer server;
    String items = ITEMS;

    @BeforeEach
    void server() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void theRevisionIsAskedAsDataAndReadWhenTheTaskCompletes() {
        // The shop writes a total that is not the sum of its items: the Aurora adds them up (RN15).
        shop("TASK_STATE_WORKING", 2, "TASK_STATE_COMPLETED", ",\"total\":\"9999.00\"");

        Optional<ShopEstimate> revised =
                negotiation(Duration.ofSeconds(5)).revise("SIN-2026-000777", "BRA2E19", new BigDecimal("4500.00"));

        assertThat(revised).isPresent();
        assertThat(revised.get().total()).isEqualByComparingTo("4810.00");
        assertThat(revised.get().shopReference()).isEqualTo("OC-SIN-2026-000777");
        assertThat(revised.get().items()).extracting(ShopEstimate.Item::held).containsOnly(false);
        JsonNode sent = requests.getFirst();
        assertThat(sent.get("method").asString()).isEqualTo("SendMessage");
        assertThat(sent.at("/params/message/parts/0/data/ceiling").asString()).isEqualTo("4500.00");
        assertThat(sent.at("/params/configuration/returnImmediately").asBoolean())
                .isTrue();
        assertThat(gets.get()).isEqualTo(3);
        assertThat(authorizations).hasSize(4).containsOnly("Bearer token-da-aurora");
    }

    // With no token, nothing leaves the Aurora: the shop is asked nothing, and the estimate it sent stands.
    @Test
    void withNoTokenTheShopIsNotAsked() {
        shop("TASK_STATE_COMPLETED", 0, "TASK_STATE_COMPLETED", "");
        A2aShopNegotiation negotiation = new A2aShopNegotiation(
                url(),
                () -> {
                    throw new IllegalStateException("No token for repair-shop-agent");
                },
                Duration.ofSeconds(5),
                Duration.ofMillis(50));

        assertThat(negotiation.revise("SIN-2026-000777", "BRA2E19", new BigDecimal("4500.00")))
                .isEmpty();
        assertThat(requests).isEmpty();
    }

    // RN15: an amount out of shape is no revision, never an exception in the turn of the policyholder.
    @Test
    void anAmountThatIsNotANumberIsNoRevision() {
        shop("TASK_STATE_COMPLETED", 0, "TASK_STATE_COMPLETED", "");
        items = ITEMS.replace("\"920.00\"", "\"novecentos e vinte\"");

        assertThat(negotiation(Duration.ofSeconds(5)).revise("SIN-2026-000777", "BRA2E19", new BigDecimal("4500.00")))
                .isEmpty();
    }

    @Test
    void aRefusalOfTheShopIsNoRevision() {
        shop("TASK_STATE_REJECTED", 0, "TASK_STATE_REJECTED", "");

        assertThat(negotiation(Duration.ofSeconds(5)).revise("SIN-2026-000777", "XYZ9Z99", new BigDecimal("4500.00")))
                .isEmpty();
    }

    // The deadline is the Aurora's: a task that never ends does not hold the turn of the conversation.
    @Test
    void aTaskThatDoesNotEndInTimeIsNoRevision() {
        shop("TASK_STATE_WORKING", Integer.MAX_VALUE, "TASK_STATE_COMPLETED", "");
        long start = System.nanoTime();

        Optional<ShopEstimate> revised =
                negotiation(Duration.ofMillis(300)).revise("SIN-2026-000777", "BRA2E19", new BigDecimal("4500.00"));

        assertThat(revised).isEmpty();
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
    }

    private A2aShopNegotiation negotiation(Duration timeout) {
        return new A2aShopNegotiation(url(), () -> "token-da-aurora", timeout, Duration.ofMillis(50));
    }

    private String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    /** A shop whose task starts in a state, stays there for some GetTask, and then ends in another, with the items. */
    private void shop(String first, int working, String last, String extra) {
        server.createContext("/.well-known/agent-card.json", exchange -> {
            byte[] body = card().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.createContext("/", exchange -> {
            authorizations.add(String.valueOf(exchange.getRequestHeaders().getFirst("Authorization")));
            JsonNode request = json.readTree(exchange.getRequestBody().readAllBytes());
            requests.add(request);
            boolean send = request.get("method").asString().equals("SendMessage");
            String state = send || gets.incrementAndGet() <= working ? first : last;
            String task = "{\"id\":\"task-1\",\"contextId\":\"ctx-1\",\"status\":{\"state\":\"" + state + "\"},"
                    + "\"artifacts\":" + (state.equals("TASK_STATE_COMPLETED") ? artifact(extra) : "[]") + "}";
            byte[] body = ("{\"jsonrpc\":\"2.0\",\"id\":" + request.get("id") + ",\"result\":"
                            + (send ? "{\"task\":" + task + "}" : task) + "}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    // The card of the shop as it serves it from lesson 15-14, in the JSON of the protocol, with this server as its
    // address.
    private String card() {
        return "{\"name\":\"Oficina Centro - orçamentos\",\"description\":\"Agente de orçamentos.\","
                + "\"supportedInterfaces\":[{\"url\":\"" + url() + "\",\"protocolBinding\":\"JSONRPC\","
                + "\"protocolVersion\":\"1.0\"}],\"version\":\"1.0.0\","
                + "\"capabilities\":{\"streaming\":false,\"pushNotifications\":false},"
                + "\"securitySchemes\":{\"aurora\":{\"httpAuthSecurityScheme\":{\"scheme\":\"Bearer\","
                + "\"bearerFormat\":\"JWT\"}}},"
                + "\"securityRequirements\":[{\"schemes\":{\"aurora\":{\"list\":[\"repair-shop.estimate.revise\"]}}}],"
                + "\"defaultInputModes\":[\"application/json\"],\"defaultOutputModes\":[\"application/json\"],"
                + "\"skills\":[{\"id\":\"revisar-orcamento\",\"name\":\"Revisar orçamento\","
                + "\"description\":\"Revisa.\",\"tags\":[\"orçamento\"]}]}";
    }

    private String artifact(String extra) {
        return "[{\"artifactId\":\"a-1\",\"parts\":[{\"data\":{\"estimateNumber\":\"OC-SIN-2026-000777\",\"items\":"
                + items + extra + "}},{\"text\":\"O melhor que a oficina faz é R$ 4.810,00.\"}]}]";
    }
}
