package br.com.aurora.assistance;

import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.application.ConversationTokens;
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
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.metadata.Usage;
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
 * Not part of the build: the tokens of one long conversation with the assistant, on the Ollama of the compose (lesson
 * 08-07). Every call to the model is counted, the rounds of the tool loop and the summary of the compaction too; the
 * conversation records what each turn spent, and goes to a person past a budget of 15,000 tokens.
 */
@SpringBootTest(properties = "aurora.assistance.conversation.token-budget=15000")
@Import(TestPolicyServer.class)
class TokenBudgetCheck {

    static final List<String> QUESTIONS = List.of(
            "Oi, tudo bem?",
            "Quais coberturas a minha apólice AUR-2026-000123 tem?",
            "E qual é a franquia de colisão?",
            "Ela cobre vidros?",
            "Cobre roubo?",
            "Bati na traseira de outro carro. A minha apólice paga o conserto do carro dele?",
            "Cobre enchente?",
            "Como eu aviso um sinistro?",
            "Qual era mesmo o número da minha apólice?",
            "A apólice AUR-2025-000789 ainda vale?",
            "Quais coberturas ela tinha?",
            "Obrigado!");

    static final AtomicInteger CALLS = new AtomicInteger();
    static final AtomicInteger TURN = new AtomicInteger();

    @TestConfiguration
    static class MeasuredModel {

        @Bean
        @Primary
        ChatModel measuredModel(OllamaChatModel ollama) {
            return new ChatModel() {
                @Override
                public ChatResponse call(Prompt prompt) {
                    ChatResponse response = ollama.call(prompt);
                    Usage usage = response.getMetadata().getUsage();
                    CALLS.incrementAndGet();
                    TURN.addAndGet(usage.getTotalTokens());
                    System.out.printf(
                            "    call: %d in, %d out%n", usage.getPromptTokens(), usage.getCompletionTokens());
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
    Clock clock;

    @Autowired
    ConversationTokens tokens;

    @Test
    void countsTheTokensOfALongConversation() {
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

        ConversationId conversation = ConversationId.newOne();
        int total = 0;
        for (int i = 0; i < QUESTIONS.size(); i++) {
            TURN.set(0);
            CALLS.set(0);
            System.out.printf("> %d. %s%n", i + 1, QUESTIONS.get(i));
            String answer = answerQuestion
                    .answer(conversation, new Question(QUESTIONS.get(i)))
                    .text();
            total += TURN.get();
            System.out.printf(
                    "  %s%n  turn %d: %d calls, %d tokens; conversation: %d tokens, %d recorded%n%n",
                    answer.strip().replaceAll("\\s+", " "),
                    i + 1,
                    CALLS.get(),
                    TURN.get(),
                    total,
                    tokens.spent(conversation));
        }
    }
}
