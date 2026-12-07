package br.com.aurora.labs.evaluators;

import br.com.aurora.labs.evaluators.Agreement.Judged;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.evaluation.FactCheckingEvaluator;
import org.springframework.ai.chat.evaluation.RelevancyEvaluator;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.evaluation.EvaluationRequest;
import org.springframework.ai.evaluation.Evaluator;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Judges the labeled answers of cases.json with the two evaluators of Spring AI, with qwen3:8b as the judge, and
 * prints what each one said, what the judge answered, and how often each agreed with the label. Run it against the
 * Ollama in the compose:
 *
 * <pre>./mvnw -q -ntp -pl labs/evaluators spring-boot:run</pre>
 */
@SpringBootApplication
public class EvaluatorsLabApplication implements ApplicationRunner {

    private final RecordingModel judge;
    private final JsonMapper json = JsonMapper.builder().build();

    EvaluatorsLabApplication(OllamaChatModel model) {
        this.judge = new RecordingModel(model);
    }

    public static void main(String[] args) {
        SpringApplication.run(EvaluatorsLabApplication.class, args);
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        JsonNode cases;
        try (InputStream in = new ClassPathResource("cases.json").getInputStream()) {
            cases = json.readTree(in);
        }
        List<Document> context = new ArrayList<>();
        for (JsonNode fact : cases.get("context")) {
            context.add(new Document(fact.asString()));
        }
        Map<String, Evaluator> evaluators = new LinkedHashMap<>();
        evaluators.put("relevancy", new RelevancyEvaluator(ChatClient.builder(judge)));
        evaluators.put(
                "fact-checking",
                FactCheckingEvaluator.builder(ChatClient.builder(judge)).build());

        for (Map.Entry<String, Evaluator> evaluator : evaluators.entrySet()) {
            System.out.printf("== %s%n", evaluator.getKey());
            List<Judged> judged = new ArrayList<>();
            long start = System.nanoTime();
            for (JsonNode c : cases.get("cases")) {
                boolean expected = c.get("expected").asBoolean();
                var request = new EvaluationRequest(
                        c.get("question").asString(), context, c.get("answer").asString());
                boolean passed = evaluator.getValue().evaluate(request).isPass();
                judged.add(new Judged(expected, passed));
                System.out.printf(
                        "%s  label %-4s  %-4s  %s  judge: %s%n",
                        c.get("id").asString(),
                        expected ? "ok" : "bad",
                        passed ? "pass" : "fail",
                        passed == expected ? "  " : (passed ? "FP" : "FF"),
                        judge.lastAnswer().replaceAll("\\s+", " "));
            }
            long seconds = (System.nanoTime() - start) / 1_000_000_000;
            Agreement agreement = Agreement.of(judged);
            System.out.printf(
                    "%s: agreed %d/%d, false passes %d, false fails %d (%d s)%n",
                    evaluator.getKey(),
                    agreement.agreed(),
                    agreement.cases(),
                    agreement.falsePasses(),
                    agreement.falseFails(),
                    seconds);
        }
    }

    /** The judge, keeping its last answer word for word: the evaluators keep only yes or no. */
    static final class RecordingModel implements ChatModel {

        private final ChatModel delegate;
        private String lastAnswer = "";

        RecordingModel(ChatModel delegate) {
            this.delegate = delegate;
        }

        @Override
        public ChatResponse call(Prompt prompt) {
            ChatResponse response = delegate.call(prompt);
            String text = Objects.requireNonNull(response.getResult(), "no generation")
                    .getOutput()
                    .getText();
            lastAnswer = text == null ? "" : text;
            return response;
        }

        @Override
        public ChatOptions getOptions() {
            return delegate.getOptions();
        }

        String lastAnswer() {
            return lastAnswer;
        }
    }
}
