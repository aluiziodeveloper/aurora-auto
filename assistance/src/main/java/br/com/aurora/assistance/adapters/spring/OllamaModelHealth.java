package br.com.aurora.assistance.adapters.spring;

import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.health.contributor.AbstractHealthIndicator;
import org.springframework.boot.health.contributor.Health;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * The health of the model (lesson 18-04): the Ollama answers within a deadline, and has the models the assistance asks
 * for. The model of INC-18 held every call with its port open; a health that only looked at the process, or at the
 * port, said nothing. It asks the list of models, not a prompt: a prompt to a cold model took 54 s (lesson 16-09), and
 * the deadline of a turn is lesson 18-05. The assistance never pulls a model (pull-model-strategy: never), so a model
 * not pulled fails every turn.
 */
public final class OllamaModelHealth extends AbstractHealthIndicator {

    private final RestClient ollama;
    private final List<String> models;
    private final Duration deadline;

    public OllamaModelHealth(String baseUrl, List<String> models, Duration deadline) {
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(deadline).build());
        requests.setReadTimeout(deadline);
        this.ollama =
                RestClient.builder().baseUrl(baseUrl).requestFactory(requests).build();
        this.models = List.copyOf(models);
        this.deadline = deadline;
    }

    // The list of models, as the Ollama answers it.
    record Tags(@Nullable List<Tag> models) {}

    record Tag(String name) {}

    // A call that fails throws: AbstractHealthIndicator reports it as DOWN, with the error. A call past the deadline
    // says "Request cancelled"; the person on call reads the deadline instead.
    @Override
    protected void doHealthCheck(Health.Builder health) {
        Tags tags;
        try {
            tags = ollama.get().uri("/api/tags").retrieve().body(Tags.class);
        } catch (ResourceAccessException e) {
            if (e.getCause() instanceof HttpTimeoutException) {
                health.down().withDetail("error", "no answer within " + deadline.toMillis() + " ms");
                return;
            }
            throw e;
        }
        List<Tag> listed = tags == null ? null : tags.models();
        List<String> pulled =
                listed == null ? List.of() : listed.stream().map(Tag::name).toList();
        List<String> missing = models.stream()
                .filter(model -> !pulled.contains(model) && !pulled.contains(model + ":latest"))
                .toList();
        if (!missing.isEmpty()) {
            health.down().withDetail("not pulled", missing);
            return;
        }
        health.up().withDetail("models", models);
    }
}
