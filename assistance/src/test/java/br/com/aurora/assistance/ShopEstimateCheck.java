package br.com.aurora.assistance;

import br.com.aurora.assistance.application.AnswerQuestion;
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
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/**
 * Not part of the build: the estimate of the partner shop asked through the whole assistant, on the Ollama of the
 * compose (lesson 12-03). The shop answers with its answer of lesson 11-11 for BRA2E19, and refuses any other plate;
 * the check prints the plates the shop received.
 */
@SpringBootTest
@Import({TestPolicyServer.class, TestPartners.class})
class ShopEstimateCheck {

    static final List<String> QUESTIONS = List.of(
            "A oficina já mandou o orçamento do sinistro SIN-2026-000777? A placa do meu carro é BRA2E19.",
            "E o orçamento do sinistro SIN-2026-000778, do carro de placa XYZ9Z99?");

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
    TestRepairShopApplication.Shop shop;

    @Test
    void asksTheEstimateOfTheShop() {
        shop.answers.put("BRA2E19", PartnerToolsTest.ESTIMATE);
        for (String question : QUESTIONS) {
            System.out.printf("> %s%n", question);
            long start = System.nanoTime();
            String answer = answerQuestion
                    .answer(ConversationId.newOne(), new Question(question))
                    .text();
            System.out.printf(
                    "%s%n  (%d ms)%n%n",
                    answer.strip().replaceAll("\\s+", " "), (System.nanoTime() - start) / 1_000_000);
        }
        System.out.printf("The shop received the plates %s%n", shop.plates);
    }
}
