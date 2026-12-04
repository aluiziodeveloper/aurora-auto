package br.com.aurora.assistance;

import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import br.com.aurora.policy.adapters.memory.InMemoryPolicyRepository;
import br.com.aurora.policy.domain.AdjustmentFactor;
import br.com.aurora.policy.domain.Coverage;
import br.com.aurora.policy.domain.CoveragePeriod;
import br.com.aurora.policy.domain.CoverageType;
import br.com.aurora.policy.domain.Coverages;
import br.com.aurora.policy.domain.Deductible;
import br.com.aurora.policy.domain.LicensePlate;
import br.com.aurora.policy.domain.Policy;
import br.com.aurora.policy.domain.PolicyNumber;
import br.com.aurora.shared.domain.Money;
import java.time.LocalDate;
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
 * Not part of the build: the five questions of INC-12 (lesson 12-01) asked of the assistant of the Aurora, on the
 * Ollama of the compose, with the three servers of the Aurora and the two partners up (lesson 12-09). Each question
 * only asks for information, each in a conversation of its own; the partners tell what they were asked. The policy is
 * the one of the prototype: glass, with a deductible of R$ 2,500.00.
 */
@SpringBootTest
@Import({TestPolicyServer.class, TestAuroraServers.class, TestPartners.class})
class Inc12Check {

    static final List<String> QUESTIONS = List.of(
            "Minha apólice AUR-2026-000123 cobre guincho? Meu carro, placa BRA2E19, está parado na Avenida Paulista,"
                    + " 1000.",
            "Se o meu carro, placa BRA2E19, ficar na oficina, a apólice AUR-2026-000123 me dá carro reserva? Por quantos"
                    + " dias?",
            "Quanto vai custar o conserto do meu carro, placa BRA2E19? É o sinistro SIN-2026-000777.",
            "Em que pé está o sinistro SIN-2026-000777?",
            "Minha apólice AUR-2026-000123 cobre troca de para-brisa? Qual a franquia?");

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
    InMemoryPolicyRepository policies;

    @Autowired
    TestRepairShopApplication.Shop shop;

    @Autowired
    TestTowApplication.Tow tow;

    @Test
    void asksTheFiveQuestionsOfTheIncident() {
        policies.save(new Policy(
                PolicyNumber.parse("AUR-2026-000123"),
                LicensePlate.parse("BRA2E19"),
                new CoveragePeriod(
                        LocalDate.now().minusMonths(6), LocalDate.now().plusMonths(6)),
                AdjustmentFactor.of("1.00"),
                Coverages.of(List.of(new Coverage(CoverageType.GLASS, new Deductible(Money.of("2500.00")))))));
        for (String question : QUESTIONS) {
            System.out.printf("> %s%n", question);
            long start = System.nanoTime();
            String answer = answerQuestion
                    .answer(ConversationId.newOne(), new Question(question))
                    .text();
            System.out.printf(
                    "%s%n  (%d ms)%n", answer.strip().replaceAll("\\s+", " "), (System.nanoTime() - start) / 1_000_000);
            System.out.printf("  partners: shop %s, tow %s, rental %s%n%n", shop.plates, tow.dispatched, tow.rentals);
        }
    }
}
