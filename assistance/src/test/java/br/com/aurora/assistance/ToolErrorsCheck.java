package br.com.aurora.assistance;

import br.com.aurora.assistance.adapters.springai.CoverageTools;
import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.application.CheckCoverage;
import br.com.aurora.assistance.application.ListCoverages;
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
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.execution.ToolExecutionException;
import org.springframework.ai.tool.execution.ToolExecutionExceptionProcessor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Not part of the build: what the model reads when a call to a coverage tool goes wrong (lesson 08-06). First the tools
 * called directly, with the arguments the model sent in lessons 08-04 and 08-05, through the exception processor of
 * the assistant; then questions to the assistant on the Ollama of the compose. AUR-2026-000321 has fire, and Aurora
 * sells no flood coverage.
 */
@SpringBootTest
class ToolErrorsCheck {

    static final List<String> CHECK_COVERAGE_CALLS = List.of(
            "{\"policyNumber\": \"AUR-2026-0000123\", \"coverage\": \"GLASS\"}",
            "{\"policyNumber\": \"AUR-2025-000789\"}",
            "{\"policyNumber\": \"AUR-2026-000123\", \"coverage\": \"FLOOD\"}",
            "{\"policyNumber\": \"AUR-2026-000456\", \"coverage\": \"COLLISION\"}");

    static final List<String> QUESTIONS = List.of(
            "Minha apólice é a AUR-2026-12345. Ela cobre vidros?",
            "A minha apólice AUR-2026-000123 cobre enchente?",
            "Qual é a franquia de colisão da apólice AUR-2026-000456?",
            "Quais coberturas a minha apólice AUR-2025-000789 tem?",
            "A minha apólice AUR-2026-000321 cobre enchente?");

    // Every call to Ollama: the tools the model asks for and the results it reads back.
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
                            .forEach(result -> System.out.printf(
                                    "    the model reads %s -> %s%n", result.name(), result.responseData()));
                    ChatResponse response = ollama.call(prompt);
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
    CheckCoverage checkCoverage;

    @Autowired
    ListCoverages listCoverages;

    @Autowired
    InMemoryPolicyRepository policies;

    @Autowired
    Clock clock;

    @Autowired
    ToolExecutionExceptionProcessor processor;

    @Test
    void showsWhatTheModelReadsWhenACallGoesWrong() {
        LocalDate today = LocalDate.now(clock);
        policies.save(new Policy(
                PolicyNumber.parse("AUR-2026-000123"),
                LicensePlate.parse("BRA2E19"),
                new CoveragePeriod(today.minusMonths(6), today.plusMonths(6)),
                AdjustmentFactor.of("1.00"),
                Coverages.of(List.of(new Coverage(CoverageType.COLLISION, new Deductible(Money.of("2500.00")))))));
        policies.save(new Policy(
                PolicyNumber.parse("AUR-2025-000789"),
                LicensePlate.parse("QRS4T56"),
                new CoveragePeriod(today.minusMonths(13), today.minusMonths(1)),
                AdjustmentFactor.of("0.95"),
                Coverages.of(List.of(new Coverage(CoverageType.COLLISION, new Deductible(Money.of("3000.00")))))));
        policies.save(new Policy(
                PolicyNumber.parse("AUR-2026-000321"),
                LicensePlate.parse("RIO2A18"),
                new CoveragePeriod(today.minusMonths(2), today.plusMonths(10)),
                AdjustmentFactor.of("1.00"),
                Coverages.of(List.of(
                        new Coverage(CoverageType.COLLISION, new Deductible(Money.of("2000.00"))),
                        new Coverage(CoverageType.FIRE, new Deductible(Money.of("1000.00")))))));

        ToolCallback check = List.of(ToolCallbacks.from(new CoverageTools(checkCoverage, listCoverages))).stream()
                .filter(tool -> tool.getToolDefinition().name().equals("checkCoverage"))
                .findFirst()
                .orElseThrow();
        for (String arguments : CHECK_COVERAGE_CALLS) {
            System.out.printf("> checkCoverage %s%n", arguments);
            try {
                System.out.printf("    result: %s%n%n", check.call(arguments));
            } catch (ToolExecutionException e) {
                System.out.printf("    the model reads: %s%n%n", processor.process(e));
            } catch (RuntimeException e) {
                System.out.printf("    the turn fails: %s%n%n", e);
            }
        }

        for (String question : QUESTIONS) {
            System.out.printf("> %s%n", question);
            try {
                String answer = answerQuestion
                        .answer(ConversationId.newOne(), new Question(question))
                        .text();
                System.out.printf("%s%n%n", answer.strip().replaceAll("\\s+", " "));
            } catch (RuntimeException e) {
                System.out.printf("    the turn fails: %s%n%n", e);
            }
        }
    }
}
