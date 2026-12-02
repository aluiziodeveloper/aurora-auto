package br.com.aurora.labs.embeddings;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.ollama.OllamaEmbeddingModel;
import org.springframework.ai.ollama.api.OllamaEmbeddingOptions;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Embeds the passages and the questions of cases.json with each model given as an argument, ranks the passages for
 * each question by cosine similarity, and prints where the right passage came. Run it against the Ollama in the
 * compose:
 *
 * <pre>./mvnw -q -ntp -pl labs/embeddings spring-boot:run -Dspring-boot.run.arguments="qwen3-embedding:0.6b"</pre>
 *
 * <p>{@code --prefixes} puts before each question and each passage what the model card asks for (cases.json); without
 * it, the texts go as they are, as Spring AI sends them.
 */
@SpringBootApplication
public class EmbeddingsLabApplication implements ApplicationRunner {

    private final OllamaEmbeddingModel embeddingModel;
    private final JsonMapper json = JsonMapper.builder().build();

    EmbeddingsLabApplication(OllamaEmbeddingModel embeddingModel) {
        this.embeddingModel = embeddingModel;
    }

    public static void main(String[] args) {
        SpringApplication.run(EmbeddingsLabApplication.class, args);
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        JsonNode cases;
        try (InputStream in = new ClassPathResource("cases.json").getInputStream()) {
            cases = json.readTree(in);
        }
        boolean prefixed = args.containsOption("prefixes");
        for (String model : args.getNonOptionArgs()) {
            JsonNode prefixes = prefixed ? cases.get("prefixes").get(model) : null;
            measure(model, cases, prefixOf(prefixes, "question"), prefixOf(prefixes, "passage"));
        }
    }

    private static String prefixOf(@Nullable JsonNode prefixes, String kind) {
        // A model with no entry, as bge-m3, needs no prefix.
        return prefixes == null ? "" : prefixes.get(kind).asString();
    }

    private void measure(String model, JsonNode cases, String questionPrefix, String passagePrefix) {
        OllamaEmbeddingOptions options = OllamaEmbeddingOptions.builder()
                .model(model)
                // Ollama sizes its threads from the host CPUs, not from the container quota.
                .numThread(Integer.parseInt(System.getenv().getOrDefault("AURORA_OLLAMA_NUM_THREAD", "4")))
                .build();
        // Warm-up: loads the model, so the load time stays out of the measurement.
        embed(List.of("Olá"), options);

        List<String> ids = new ArrayList<>();
        List<String> texts = new ArrayList<>();
        for (JsonNode passage : cases.get("passages")) {
            ids.add(passage.get("id").asString());
            texts.add(passagePrefix + passage.get("text").asString());
        }
        long start = System.nanoTime();
        List<float[]> vectors = embed(texts, options);
        long passagesMillis = (System.nanoTime() - start) / 1_000_000;
        Map<String, float[]> passages = new LinkedHashMap<>();
        for (int i = 0; i < ids.size(); i++) {
            passages.put(ids.get(i), vectors.get(i));
        }
        float[] first = vectors.getFirst();
        System.out.printf(
                "== %s%s: %d dimensions, length %.3f; %d passages in %d ms%n",
                model,
                questionPrefix.isEmpty() && passagePrefix.isEmpty() ? "" : " (prefixes)",
                first.length,
                length(first),
                ids.size(),
                passagesMillis);

        List<Integer> positions = new ArrayList<>();
        for (JsonNode question : cases.get("questions")) {
            float[] vector = embed(List.of(questionPrefix + question.get("text").asString()), options)
                    .getFirst();
            Ranking ranking = Ranking.of(vector, passages);
            String expected = question.get("expected").asString();
            int position = ranking.positionOf(expected);
            positions.add(position);
            Ranking.Scored top = ranking.passages().getFirst();
            System.out.printf(
                    "%s  %s  %2d  first %s %.2f%s%n",
                    question.get("id").asString(),
                    expected,
                    position,
                    top.id(),
                    top.similarity(),
                    position == 1
                            ? ""
                            : String.format(
                                    "  (%s %.2f)",
                                    expected,
                                    ranking.passages().get(position - 1).similarity()));
        }
        Score score = Score.of(positions);
        System.out.printf(
                "%s: first %d/%d, first three %d/%d, MRR %.2f%n",
                model, score.top1(), score.questions(), score.top3(), score.questions(), score.meanReciprocalRank());

        for (JsonNode pair : cases.get("pairs")) {
            List<float[]> two =
                    embed(List.of(pair.get("a").asString(), pair.get("b").asString()), options);
            System.out.printf(
                    "  %-10s %.2f  \"%s\"%n",
                    pair.get("label").asString(),
                    Similarity.cosine(two.get(0), two.get(1)),
                    pair.get("b").asString());
        }
    }

    private static double length(float[] vector) {
        double sum = 0;
        for (float x : vector) {
            sum += x * x;
        }
        return Math.sqrt(sum);
    }

    private List<float[]> embed(List<String> texts, OllamaEmbeddingOptions options) {
        return embeddingModel.call(new EmbeddingRequest(texts, options)).getResults().stream()
                .map(Embedding::getOutput)
                .toList();
    }
}
