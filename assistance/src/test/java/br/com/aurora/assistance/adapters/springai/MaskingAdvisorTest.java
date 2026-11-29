package br.com.aurora.assistance.adapters.springai;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.domain.NoticeDraft;
import br.com.aurora.assistance.domain.Question;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.core.io.ClassPathResource;
import reactor.core.publisher.Flux;

class MaskingAdvisorTest {

    private final List<Prompt> prompts = new ArrayList<>();

    private ChatClient.Builder builder(String answer) {
        ChatModel model = prompt -> {
            prompts.add(prompt);
            return new ChatResponse(List.of(new Generation(new AssistantMessage(answer))));
        };
        return ChatClient.builder(model).defaultAdvisors(new MaskingAdvisor());
    }

    @Test
    void theModelSeesNoPersonalData() {
        builder("Anotado.")
                .build()
                .prompt()
                .system("Você é o assistente da Aurora.")
                .user("Meu CPF é 123.456.789-09, a placa é bra-2e19 e o e-mail, ana@exemplo.com.br.")
                .call()
                .content();

        Prompt sent = prompts.getFirst();
        assertThat(sent.getUserMessage().getText())
                .isEqualTo("Meu CPF é [CPF], a placa é PLACA-1 e o e-mail, [e-mail].");
        assertThat(sent.getSystemMessage().getText()).isEqualTo("Você é o assistente da Aurora.");
    }

    @Test
    void thePlateComesBackInTheAnswer() {
        String answer = builder("Anotei a placa PLACA-1.")
                .build()
                .prompt()
                .user("A placa é BRA2E19.")
                .call()
                .content();

        assertThat(answer).isEqualTo("Anotei a placa BRA2E19.");
    }

    @Test
    void theStreamedCallIsMaskedToo() {
        ChatModel model = new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                throw new UnsupportedOperationException("this model only streams");
            }

            @Override
            public Flux<ChatResponse> stream(Prompt prompt) {
                prompts.add(prompt);
                return Flux.just("Anotei a placa ", "PLACA-1", ".")
                        .map(part -> new ChatResponse(List.of(new Generation(new AssistantMessage(part)))));
            }
        };

        String answer = String.join(
                "",
                ChatClient.builder(model)
                        .defaultAdvisors(new MaskingAdvisor())
                        .build()
                        .prompt()
                        .user("Meu CPF é 123.456.789-09 e a placa é BRA2E19.")
                        .stream()
                        .content()
                        .collectList()
                        .block());

        assertThat(prompts.getFirst().getUserMessage().getText()).isEqualTo("Meu CPF é [CPF] e a placa é PLACA-1.");
        assertThat(answer).isEqualTo("Anotei a placa BRA2E19.");
    }

    @Test
    void thePlateComesBackWhenThePseudonymArrivesInParts() {
        // The parts in which qwen3:8b streamed the pseudonym in StreamingCheck (lesson 06-11).
        List<String> parts =
                streamed("A placa é BRA2E19.", "A", " pl", "aca", " PL", "ACA", "-", "1", " está", " correta.");

        assertThat(String.join("", parts)).isEqualTo("A placa BRA2E19 está correta.");
        assertThat(parts).noneMatch(part -> part.contains("PL"));
    }

    private List<String> streamed(String question, String... answer) {
        ChatModel model = new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                throw new UnsupportedOperationException("this model only streams");
            }

            @Override
            public Flux<ChatResponse> stream(Prompt prompt) {
                return Flux.fromArray(answer)
                        .map(part -> new ChatResponse(List.of(new Generation(new AssistantMessage(part)))));
            }
        };
        return ChatClient.builder(model).defaultAdvisors(new MaskingAdvisor()).build().prompt().user(question).stream()
                .content()
                .collectList()
                .blockOptional()
                .orElseThrow();
    }

    @Test
    void theSchemaValidationSeesThePlateAlreadyBack() {
        // The model answers with the pseudonym; validateSchema() (lesson 06-08) must see BRA2E19, or it asks again.
        var extractor = new ChatClientNoticeExtractor(
                builder("""
                        {"policyNumber": null, "plate": "PLACA-1", "eventDate": "2026-11-27"}"""),
                new SystemPrompt(
                        new ClassPathResource("prompts/notice-extraction-v2.st"),
                        Clock.fixed(Instant.parse("2026-11-28T15:00:00Z"), ZoneOffset.UTC)));

        NoticeDraft draft = extractor.extract(new Question("Ontem bateram no meu carro, placa bra-2e19."));

        assertThat(draft.plate()).isEqualTo("BRA2E19");
        assertThat(prompts).hasSize(1);
    }
}
