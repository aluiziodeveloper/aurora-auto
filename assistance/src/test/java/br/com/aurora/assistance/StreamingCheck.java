package br.com.aurora.assistance;

import br.com.aurora.assistance.adapters.springai.ChatClientAssistantModel;
import br.com.aurora.assistance.adapters.springai.MaskingAdvisor;
import br.com.aurora.assistance.adapters.springai.SystemPrompt;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.session.SessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.Resource;
import reactor.core.publisher.Flux;

/**
 * Not part of the build: streams one answer from the Ollama in the compose and shows the parts. Run it with
 * -Dtest=StreamingCheck -Dsurefire.failIfNoSpecifiedTests=false; through the OpenAI API with
 * -Dspring.ai.model.chat=openai (lesson 06-11).
 */
@SpringBootTest
class StreamingCheck {

    static final Question QUESTION =
            new Question("Bateram no meu carro, placa BRA2E19, e quero abrir o aviso de sinistro."
                    + " Confirme a placa que eu informei e diga o que acontece agora.");

    @Autowired
    ChatModel chatModel;

    @Autowired
    SessionService sessions;

    @Value("${aurora.assistance.system-prompt}")
    Resource prompt;

    @Test
    void streamsOneAnswer() {
        List<String> fromModel = new ArrayList<>();
        ChatModel recording = new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                return chatModel.call(prompt);
            }

            // Without it, the options of application.yaml (the model, the temperature) do not reach the provider.
            @Override
            public ChatOptions getOptions() {
                return chatModel.getOptions();
            }

            @Override
            public Flux<ChatResponse> stream(Prompt prompt) {
                return chatModel.stream(prompt).doOnNext(part -> {
                    String text = part.getResult() == null
                            ? null
                            : part.getResult().getOutput().getText();
                    fromModel.add(text == null ? "" : text);
                });
            }
        };
        var model = new ChatClientAssistantModel(
                ChatClient.builder(recording).defaultAdvisors(new MaskingAdvisor()),
                new SystemPrompt(prompt, Clock.systemUTC()),
                sessions);

        // The first call loads the model in the Ollama: it is not timed.
        model.answer(ConversationId.newOne(), new Question("Bom dia."));
        fromModel.clear();

        List<String> parts = new ArrayList<>();
        List<Long> arrivals = new ArrayList<>();
        long start = System.nanoTime();
        var answer = model.answer(ConversationId.newOne(), QUESTION, part -> {
            arrivals.add((System.nanoTime() - start) / 1_000_000);
            parts.add(part);
        });
        long total = (System.nanoTime() - start) / 1_000_000;

        System.out.printf("%s%n", chatModel.getClass().getSimpleName());
        System.out.printf(
                "first part after %d ms; whole answer after %d ms; %d parts%n",
                arrivals.getFirst(), total, parts.size());
        System.out.printf("--- what the model wrote, part by part%n%s%n", String.join("|", fromModel));
        System.out.printf("--- what the policyholder got, part by part%n%s%n", String.join("|", parts));
        System.out.printf("--- answer%n%s%n", answer.orElseThrow().text());
    }
}
