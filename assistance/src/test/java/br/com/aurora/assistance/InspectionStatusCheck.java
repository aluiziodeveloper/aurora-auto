package br.com.aurora.assistance;

import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import br.com.aurora.inspection.application.InspectionRepository;
import br.com.aurora.inspection.domain.Inspection;
import java.util.List;
import java.util.UUID;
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
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/**
 * Not part of the build: the inspection asked through the whole assistant, on the Ollama of the compose (lesson 12-04).
 * The inspection server has one inspection scheduled; aurora_inspection_inspectionStatus reaches the model for the
 * first time, on the list of the assistant.
 */
@SpringBootTest
@Import({TestPolicyServer.class, TestAuroraServers.class})
class InspectionStatusCheck {

    static final String CLAIM = "5f0c7a52-2d4e-4a8b-9b1e-7a3c2e9d4f10";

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
    }

    @Autowired
    AnswerQuestion answerQuestion;

    @Autowired
    InspectionRepository inspections;

    @Test
    void asksTheInspection() {
        inspections.save(
                Inspection.schedule(inspections.nextId(), UUID.fromString(CLAIM), "AUR-2026-000123", "BRA2E19"));
        for (String question : List.of("Em que pé está a vistoria do meu carro? O sinistro é " + CLAIM + ".")) {
            System.out.printf("> %s%n", question);
            long start = System.nanoTime();
            String answer = answerQuestion
                    .answer(ConversationId.newOne(), new Question(question))
                    .text();
            System.out.printf(
                    "%s%n  (%d ms)%n%n",
                    answer.strip().replaceAll("\\s+", " "), (System.nanoTime() - start) / 1_000_000);
        }
    }
}
