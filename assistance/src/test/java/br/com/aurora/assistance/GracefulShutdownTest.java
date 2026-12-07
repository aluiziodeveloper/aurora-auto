package br.com.aurora.assistance;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.context.ApplicationListener;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Lesson 18-04: the assistance stops without cutting what is in flight. On SIGTERM it stops being ready, so that no
 * new work comes to it, and the web server answers the requests it already took before it closes. Spring Boot does it
 * by default (server.shutdown: graceful); this test keeps it so.
 */
class GracefulShutdownTest {

    @Test
    void aRequestInFlightIsAnsweredAndTheAssistanceStopsBeingReady() throws Exception {
        CountDownLatch asked = new CountDownLatch(1);
        HttpServer ollama = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        ollama.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        // The model takes 1.5 s to list its models: within the deadline of 2 s, and long enough to stop meanwhile.
        ollama.createContext("/", exchange -> {
            asked.countDown();
            HealthTest.sleep(Duration.ofMillis(1500));
            byte[] body = HealthTest.BOTH_MODELS.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        ollama.start();
        List<ReadinessState> readiness = new CopyOnWriteArrayList<>();
        SpringApplication application = new SpringApplication(AssistanceApplication.class);
        application.addListeners((ApplicationListener<AvailabilityChangeEvent<?>>) event -> {
            if (event.getState() instanceof ReadinessState state) {
                readiness.add(state);
            }
        });
        try {
            ConfigurableApplicationContext assistance = application.run(
                    "--server.port=0",
                    "--spring.ai.ollama.base-url=http://localhost:"
                            + ollama.getAddress().getPort());
            String port = assistance.getEnvironment().getRequiredProperty("local.server.port");

            CompletableFuture<HttpResponse<String>> inFlight = HttpClient.newHttpClient()
                    .sendAsync(
                            HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/actuator/health"))
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            assertThat(asked.await(10, TimeUnit.SECONDS))
                    .as("the health asked the model")
                    .isTrue();
            assistance.close();

            // The request in flight waited for the model, and was answered: the assistance is no longer ready, so the
            // health as a whole is down, with the model up.
            HttpResponse<String> answered = inFlight.get(10, TimeUnit.SECONDS);
            HealthTest.Reply health = new HealthTest.Reply(answered.statusCode(), answered.body(), Duration.ZERO);
            assertThat(health.status()).as("the request in flight").isEqualTo(503);
            assertThat(health.component("model")).contains("\"status\":\"UP\"");
            assertThat(health.component("readinessState")).contains("\"status\":\"OUT_OF_SERVICE\"");
            assertThat(readiness).endsWith(ReadinessState.REFUSING_TRAFFIC);
        } finally {
            ollama.stop(0);
        }
    }
}
