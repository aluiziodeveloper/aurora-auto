package br.com.aurora.assistance;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import org.jspecify.annotations.Nullable;

/**
 * A server in place of an Ollama, for the tests of lesson 18-05. One that holds: it takes each call, holds it, and
 * closes the connection with no answer, as the model of INC-18 (lesson 18-01). One that answers: every chat gets the
 * same answer. Each keeps the bodies of the calls it got.
 */
final class FakeOllama implements AutoCloseable {

    private final HttpServer server;
    private final List<String> calls = new CopyOnWriteArrayList<>();

    private FakeOllama(HttpServer server) {
        this.server = server;
    }

    static FakeOllama holding(Duration hold) {
        return start(hold, null);
    }

    static FakeOllama answering(String text) {
        return start(Duration.ZERO, text);
    }

    private static FakeOllama start(Duration hold, @Nullable String text) {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
            FakeOllama fake = new FakeOllama(server);
            server.createContext("/api/chat", exchange -> {
                fake.calls.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                if (text == null) {
                    HealthTest.sleep(hold);
                    exchange.close();
                    return;
                }
                byte[] body = ("{\"model\":\"standby\",\"created_at\":\"2026-12-07T00:00:00Z\","
                                + "\"message\":{\"role\":\"assistant\",\"content\":\"" + text + "\"},"
                                + "\"done\":true,\"done_reason\":\"stop\",\"prompt_eval_count\":1,\"eval_count\":1}")
                        .getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return fake;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    List<String> calls() {
        return calls;
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
