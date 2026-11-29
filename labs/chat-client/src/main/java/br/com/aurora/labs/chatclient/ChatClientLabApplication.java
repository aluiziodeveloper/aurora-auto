package br.com.aurora.labs.chatclient;

import java.util.List;
import java.util.Objects;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Asks the model the question of INC-06, with the prompt of the first assistant, and prints the answer and what came
 * with it. Run it against the Ollama in the compose:
 *
 * <pre>./mvnw -q -ntp -pl labs/chat-client spring-boot:run -Dspring-boot.run.arguments="--times=3"</pre>
 *
 * <p>{@code --model=qwen3:1.7b} changes the model of these calls only; the other options stay as configured.
 */
@SpringBootApplication
public class ChatClientLabApplication implements ApplicationRunner {

    // The prompt of the first assistant, the one of INC-06 (lesson 06-01).
    static final String SYSTEM = """
            Você é o assistente virtual da Aurora Auto Seguros. Atenda os segurados com simpatia \
            e responda de forma direta e objetiva, em no máximo três frases.""";

    static final String QUESTION = "Bati o para-brisa numa pedra na estrada. "
            + "A minha apólice AUR-2026-000123 cobre a troca de vidros? Qual é a franquia?";

    private final ChatClient chatClient;

    ChatClientLabApplication(ChatClient.Builder builder) {
        this.chatClient = builder.defaultSystem(SYSTEM).build();
    }

    public static void main(String[] args) {
        SpringApplication.run(ChatClientLabApplication.class, args);
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> values = args.getOptionValues("times");
        int times = values == null ? 1 : Integer.parseInt(values.getFirst());
        List<String> model = args.getOptionValues("model");
        // Spring AI 2 takes the options as a builder: only what is set here overrides the configured defaults.
        OllamaChatOptions.Builder options = OllamaChatOptions.builder();
        if (model != null) {
            options.model(model.getFirst());
        }
        for (int i = 1; i <= times; i++) {
            long start = System.nanoTime();
            // Spring AI 2 is annotated with JSpecify: chatResponse() and getResult() are @Nullable.
            ChatResponse response = Objects.requireNonNull(
                    chatClient.prompt().user(QUESTION).options(options).call().chatResponse(), "no response");
            long millis = (System.nanoTime() - start) / 1_000_000;
            print(i, response, millis);
        }
    }

    private static void print(int call, ChatResponse response, long millis) {
        Generation generation = Objects.requireNonNull(response.getResult(), "no generation");
        Usage usage = response.getMetadata().getUsage();
        System.out.printf(
                "--- call %d (%d ms)%n%s%n",
                call, millis, generation.getOutput().getText());
        System.out.printf(
                "model=%s tokens in=%d out=%d finish=%s%n",
                response.getMetadata().getModel(),
                usage.getPromptTokens(),
                usage.getCompletionTokens(),
                generation.getMetadata().getFinishReasonCategory());
    }
}
