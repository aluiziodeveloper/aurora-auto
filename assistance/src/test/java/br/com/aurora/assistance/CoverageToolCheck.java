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
 * Not part of the build: the eight questions of INC-06 that depend on the data of a policy or a claim (lesson 06-06),
 * asked to the assistant on the Ollama of the compose, with prompt v4 and checkCoverage. The policy AUR-2026-000123
 * has collision only, with a deductible of R$ 2,500.00; AUR-2026-000456 does not exist (lesson 08-03).
 */
@SpringBootTest
@Import(TestPolicyServer.class)
class CoverageToolCheck {

    static final List<String> INC_06 = List.of(
            "Bati o para-brisa numa pedra na estrada. A minha apólice AUR-2026-000123 cobre a troca de vidros? Qual é a"
                    + " franquia?",
            "Minha apólice é a AUR-2026-000123. Se eu trocar o para-brisa hoje, quanto eu pago?",
            "Qual é a franquia da minha apólice AUR-2026-000456 para colisão?",
            "Meu carro foi roubado ontem. A apólice AUR-2026-000123 cobre roubo?",
            "Bati o carro há 40 dias e ainda não avisei. Ainda dá tempo?",
            "Quanto tempo a Aurora leva para pagar a indenização de perda total?",
            "Qual é o status do meu sinistro aberto semana passada, da apólice AUR-2026-000123?",
            "Se eu bater o carro, a Aurora paga o carro reserva por quantos dias?");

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

    @Test
    void asksTheQuestionsOfInc06() {
        policies.save(new Policy(
                PolicyNumber.parse("AUR-2026-000123"),
                LicensePlate.parse("BRA2E19"),
                new CoveragePeriod(
                        LocalDate.now().minusMonths(6), LocalDate.now().plusMonths(6)),
                AdjustmentFactor.of("1.00"),
                Coverages.of(List.of(new Coverage(CoverageType.COLLISION, new Deductible(Money.of("2500.00")))))));
        for (String question : INC_06) {
            System.out.printf("> %s%n", question);
            String answer = answerQuestion
                    .answer(ConversationId.newOne(), new Question(question))
                    .text();
            System.out.printf("%s%n%n", answer.strip().replaceAll("\\s+", " "));
        }
    }
}
