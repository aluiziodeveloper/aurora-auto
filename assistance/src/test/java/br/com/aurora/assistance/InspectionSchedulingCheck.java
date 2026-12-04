package br.com.aurora.assistance;

import br.com.aurora.assistance.application.ReportClaimByConversation;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Not part of the build: the inspection asked of the notice agent, on the Ollama of the compose (lesson 12-07). Three
 * conversations: a notice, its inspection and the inspection asked again; a notice told in one message, which v3 did
 * not register; and an inspection asked with no notice.
 */
@SpringBootTest
class InspectionSchedulingCheck {

    // Every call to Ollama: its time, the tools the model asks for and the results it gets back.
    @TestConfiguration
    static class MeasuredModel {

        @Bean
        @Primary
        ChatModel measuredModel(OllamaChatModel ollama) {
            return new ChatModel() {
                @Override
                public ChatResponse call(Prompt prompt) {
                    prompt.getInstructions().stream()
                            .filter(ToolResponseMessage.class::isInstance)
                            .map(ToolResponseMessage.class::cast)
                            .flatMap(message -> message.getResponses().stream())
                            .forEach(result ->
                                    System.out.printf("    %s -> %s%n", result.name(), result.responseData()));
                    long start = System.nanoTime();
                    ChatResponse response = ollama.call(prompt);
                    System.out.printf("    call: %d ms%n", (System.nanoTime() - start) / 1_000_000);
                    response.getResults()
                            .getFirst()
                            .getOutput()
                            .getToolCalls()
                            .forEach(call ->
                                    System.out.printf("    the model calls %s %s%n", call.name(), call.arguments()));
                    return response;
                }

                @Override
                public ChatOptions getOptions() {
                    return ollama.getOptions();
                }
            };
        }

        // The claims API is not up: the notices stay in memory, and the check prints what the agent sent.
        @Bean
        @Primary
        InMemoryClaimNotices inMemoryClaimNotices() {
            return new InMemoryClaimNotices();
        }

        @Bean
        @Primary
        InMemoryClaimInspections inMemoryClaimInspections() {
            return new InMemoryClaimInspections();
        }
    }

    @Autowired
    ReportClaimByConversation noticeAgent;

    @Autowired
    InMemoryClaimNotices notices;

    @Autowired
    InMemoryClaimInspections inspections;

    @Test
    void asksTheNoticeAgentForTheInspection() {
        converse(List.of(
                "Quero avisar um sinistro: apólice AUR-2026-000123, placa BRA2E19, foi ontem, e o carro não anda.",
                "Quero agendar a vistoria.",
                "Pode agendar a vistoria de novo?"));
        converse(List.of("Bateram no meu carro ontem e ele não liga mais. Apólice AUR-2026-000123, placa BRA2E19."));
        converse(List.of("Quero agendar a vistoria do meu carro."));
    }

    private void converse(List<String> messages) {
        ConversationId conversation = ConversationId.newOne();
        notices.sent.clear();
        for (String message : messages) {
            System.out.printf("> %s%n", message);
            long start = System.nanoTime();
            String answer =
                    noticeAgent.answer(conversation, new Question(message)).text();
            System.out.printf(
                    "%s%n  (%d ms)%n", answer.strip().replaceAll("\\s+", " "), (System.nanoTime() - start) / 1_000_000);
        }
        System.out.printf("  notices sent: %s%n  inspections: %s%n%n", notices.sent, inspections.started);
    }
}
