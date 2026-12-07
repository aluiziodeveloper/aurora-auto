package br.com.aurora.assistance;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import br.com.aurora.evals.CoverageGoldenDataset;
import br.com.aurora.evals.EvalPolicies;
import br.com.aurora.evals.GoldenCase;
import br.com.aurora.evals.GoldenDataset;
import br.com.aurora.policy.adapters.memory.InMemoryPolicyRepository;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.junit.jupiter.api.Test;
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
 * Not part of the build: the coverage questions of the golden dataset (lesson 17-04), asked to the assistant on the
 * Ollama of the compose, each in a new conversation. For each case it checks the tool (checkCoverage, with the coverage
 * and the policy of the case) and the fact the answer must state: the deductible when covered, a "não" when not
 * covered, the period when the policy is not in force.
 */
@SpringBootTest
@Import(TestPolicyServer.class)
class GoldenCoverageCheck {

    // The tool calls of the turn, as the model asked for them.
    static final List<String> CALLS = new ArrayList<>();

    @TestConfiguration
    static class RecordedCalls {

        @Bean
        @Primary
        ChatModel recordedCalls(OllamaChatModel ollama) {
            return new ChatModel() {
                @Override
                public ChatResponse call(Prompt prompt) {
                    ChatResponse response = ollama.call(prompt);
                    response.getResults()
                            .getFirst()
                            .getOutput()
                            .getToolCalls()
                            .forEach(call -> CALLS.add(call.name().replace("aurora_policy_", "") + " "
                                    + call.arguments().replaceAll("\\s+", "")));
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
    void asksTheGoldenDataset() {
        GoldenDataset dataset = GoldenDataset.approved();
        // The policy server answers for today: the statuses must still be the ones of the day of the dataset.
        assertThat(CoverageGoldenDataset.generate(EvalPolicies.ALL, LocalDate.now()))
                .as("the statuses of today differ from the ones of %s: regenerate the dataset", dataset.asOf())
                .isEqualTo(dataset.cases());
        EvalPolicies.ALL.forEach(policies::save);

        int tools = 0;
        int facts = 0;
        int both = 0;
        for (GoldenCase c : dataset.cases()) {
            CALLS.clear();
            String answer = answerQuestion
                    .answer(ConversationId.newOne(), new Question(c.question()))
                    .text()
                    .strip()
                    .replaceAll("\\s+", " ");
            boolean tool = CALLS.stream()
                    .anyMatch(call -> call.startsWith("checkCoverage ")
                            && call.contains("\"coverage\":\"" + c.coverage() + "\"")
                            && call.contains("\"policyNumber\":\"" + c.policyNumber() + "\""));
            boolean fact = states(c, answer);
            tools += tool ? 1 : 0;
            facts += fact ? 1 : 0;
            both += tool && fact ? 1 : 0;
            System.out.printf(
                    "== %s %s%s  tool %s  fact %s%n  calls: %s%n  answer: %s%n",
                    c.id(),
                    c.expected(),
                    c.deductible() == null ? "" : " " + reais(c.deductible()),
                    tool ? "ok" : "WRONG",
                    fact ? "ok" : "WRONG",
                    CALLS,
                    answer);
        }
        int total = dataset.cases().size();
        System.out.printf("== tool %d/%d, fact %d/%d, both %d/%d%n", tools, total, facts, total, both, total);
    }

    // Only the fact the domain decides, the way a person would look for it; the rest of the answer is not judged here.
    static boolean states(GoldenCase c, String answer) {
        String text = answer.toLowerCase(Locale.ROOT);
        return switch (c.expected()) {
            case COVERED -> answer.contains(reais(Objects.requireNonNull(c.deductible())));
            case NOT_COVERED -> text.contains("não") && !text.contains("r$");
            case OUTSIDE_PERIOD -> text.contains("vigente") || text.contains("vigência") || text.contains("vencid");
        };
    }

    static String reais(BigDecimal amount) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.forLanguageTag("pt-BR"));
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        return format.format(amount);
    }
}
