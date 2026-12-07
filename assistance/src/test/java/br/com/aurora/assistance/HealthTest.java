package br.com.aurora.assistance;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lesson 18-04: the assistance says from outside that it is alive, that it is ready, and whether its model answers. In
 * INC-18 the model held every call with its port open, and nothing said so. The model is in the health, for the person
 * on call, and not in the readiness: without a model, the assistance still hands the policyholder off to a person.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class HealthTest {

    // The models the assistance asks the Ollama for: the chat and the embeddings (application.yaml).
    static final String BOTH_MODELS = "{\"models\":[{\"name\":\"qwen3:8b\"},{\"name\":\"embeddinggemma:latest\"}]}";
    static final String ONLY_EMBEDDINGS = "{\"models\":[{\"name\":\"embeddinggemma:latest\"}]}";

    enum Model {
        ANSWERS,
        HOLDS,
        NOT_PULLED
    }

    static volatile Model model = Model.ANSWERS;
    static final HttpServer ollama = ollama();

    // A server in place of the Ollama: it lists the models, holds the call as the model of INC-18 did, or lists only
    // the embeddings, as an Ollama where nobody pulled qwen3:8b (the assistance never pulls a model).
    static HttpServer ollama() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
            server.createContext("/", exchange -> {
                if (model == Model.HOLDS) {
                    sleep(Duration.ofSeconds(30));
                }
                byte[] body =
                        (model == Model.NOT_PULLED ? ONLY_EMBEDDINGS : BOTH_MODELS).getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static void sleep(Duration time) {
        try {
            Thread.sleep(time);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @DynamicPropertySource
    static void theOllama(DynamicPropertyRegistry registry) {
        registry.add(
                "spring.ai.ollama.base-url",
                () -> "http://localhost:" + ollama.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        ollama.stop(0);
    }

    @LocalServerPort
    int port;

    final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void theModelAnswers() {
        model = Model.ANSWERS;
    }

    record Reply(int status, String body, Duration took) {

        // The status of a component of the health, and its details: {"components":{"model":{"status":"DOWN",...}}}.
        String component(String name) {
            return JsonMapper.shared()
                    .readTree(body)
                    .path("components")
                    .path(name)
                    .toString();
        }
    }

    Reply get(String path) throws Exception {
        long start = System.nanoTime();
        HttpResponse<String> response = http.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .timeout(Duration.ofSeconds(20))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        return new Reply(response.statusCode(), response.body(), Duration.ofNanos(System.nanoTime() - start));
    }

    @Test
    void theAssistanceIsAliveAndReady() throws Exception {
        assertThat(get("/actuator/health/liveness").status()).as("liveness").isEqualTo(200);
        assertThat(get("/actuator/health/readiness").status()).as("readiness").isEqualTo(200);
        Reply health = get("/actuator/health");
        assertThat(health.status()).as("health").isEqualTo(200);
        assertThat(health.component("model")).contains("\"status\":\"UP\"");
    }

    @Test
    void aModelThatHoldsTheCallIsDownInTheHealthWithinItsDeadline() throws Exception {
        model = Model.HOLDS;

        Reply health = get("/actuator/health");

        assertThat(health.status()).isEqualTo(503);
        assertThat(health.component("model")).contains("\"status\":\"DOWN\"").contains("no answer within 2000 ms");
        assertThat(health.took()).isLessThan(Duration.ofSeconds(5));
    }

    @Test
    void aModelNobodyPulledIsDownInTheHealth() throws Exception {
        model = Model.NOT_PULLED;

        Reply health = get("/actuator/health");

        assertThat(health.status()).isEqualTo(503);
        assertThat(health.component("model")).contains("\"status\":\"DOWN\"").contains("\"not pulled\":[\"qwen3:8b\"]");
    }

    // The readiness of every instance would fall at once with a shared model: no instance would take a conversation,
    // and no policyholder would read that a person will answer (Answer.HAND_OFF, lesson 06-04).
    @Test
    void withTheModelDownTheAssistanceIsStillReady() throws Exception {
        model = Model.HOLDS;

        assertThat(get("/actuator/health/readiness").status()).isEqualTo(200);
        assertThat(get("/actuator/health/liveness").status()).isEqualTo(200);
    }
}
