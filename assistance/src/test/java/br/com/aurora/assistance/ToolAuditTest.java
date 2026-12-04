package br.com.aurora.assistance;

import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.text;
import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.toolCall;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.adapters.springai.ScriptedChatModel;
import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import br.com.aurora.assistance.domain.RepairEstimate;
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
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.SessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import reactor.core.publisher.Flux;

/** RN13: every tool call is audited: who, what, when, with which scope and what result (lesson 08-11). */
@SpringBootTest
@Import(TestPolicyServer.class)
class ToolAuditTest {

    static ScriptedChatModel model = ScriptedChatModel.of();

    @TestConfiguration
    static class Scripted {

        // The claims API of the back office, in memory, with the estimates of lesson 08-10.
        @Bean
        @Primary
        InMemoryRepairEstimates inMemoryRepairEstimates() {
            return new InMemoryRepairEstimates();
        }

        @Bean
        @Primary
        ChatModel scriptedModel() {
            return new ChatModel() {
                @Override
                public ChatResponse call(Prompt prompt) {
                    return model.call(prompt);
                }

                @Override
                public Flux<ChatResponse> stream(Prompt prompt) {
                    return model.stream(prompt);
                }

                @Override
                public ChatOptions getOptions() {
                    return model.getOptions();
                }
            };
        }
    }

    @Autowired
    AnswerQuestion answerQuestion;

    @Autowired
    SessionService sessions;

    @Autowired
    InMemoryPolicyRepository policies;

    @Autowired
    InMemoryRepairEstimates estimates;

    @BeforeEach
    void aPolicyWithCollisionOnly() {
        policies.save(new Policy(
                PolicyNumber.parse("AUR-2026-000123"),
                LicensePlate.parse("BRA2E19"),
                new CoveragePeriod(
                        LocalDate.now().minusMonths(6), LocalDate.now().plusMonths(6)),
                AdjustmentFactor.of("1.00"),
                Coverages.of(List.of(new Coverage(CoverageType.COLLISION, new Deductible(Money.of("2500.00")))))));
    }

    @Test
    void aToolCallLeavesTheConversationTheCallAndItsResult() {
        ConversationId conversation = ConversationId.newOne();
        model = ScriptedChatModel.of(
                toolCall(
                        "aurora_policy_checkCoverage",
                        "{\"policyNumber\": \"AUR-2026-000123\", \"coverage\": \"GLASS\"}"),
                text("A sua apólice não cobre vidros."));

        answerQuestion.answer(conversation, new Question("A minha apólice AUR-2026-000123 cobre vidros?"));

        List<Map<String, Object>> audit = audit(conversation);
        assertThat(audit).hasSize(1);
        assertThat(audit.getFirst())
                .containsEntry("tool", "aurora_policy_checkCoverage")
                .containsEntry("toolCallId", "call-1")
                .containsEntry("arguments", "{\"policyNumber\": \"AUR-2026-000123\", \"coverage\": \"GLASS\"}")
                .containsEntry("outcome", "ANSWERED")
                .containsKeys("result", "at", "scopes");
    }

    // The result of a tool of the policy server is the content list the model read, with the problem inside (12-02).
    @Test
    void aProblemIsAuditedWithTheProblemTheModelRead() {
        ConversationId conversation = ConversationId.newOne();
        model = ScriptedChatModel.of(
                toolCall(
                        "aurora_policy_checkCoverage",
                        "{\"policyNumber\": \"AUR-2026-999999\", \"coverage\": \"GLASS\"}"),
                text("Não encontrei essa apólice."));

        answerQuestion.answer(conversation, new Question("A minha apólice AUR-2026-999999 cobre vidros?"));

        assertThat(audit(conversation))
                .singleElement()
                .satisfies(call -> assertThat(call)
                        .containsEntry("outcome", "PROBLEM")
                        .hasEntrySatisfying(
                                "result",
                                result -> assertThat(result)
                                        .asString()
                                        .startsWith("[{\"text\":\"{\\\"problem\\\":\\\"Não existe apólice")));
    }

    // RN02: the call that waits for an adjuster did not run, and it is the one an auditor looks for first.
    @Test
    void aCallThatWaitsForAnAdjusterLeavesItsTrail() {
        UUID large = UUID.fromString("00000000-0000-0000-0000-0000000078e0");
        estimates.save(RepairEstimate.open(large, new BigDecimal("7800.00"), RepairEstimate.Approver.ADJUSTER));
        ConversationId conversation = ConversationId.newOne();
        model = ScriptedChatModel.of(toolCall("authorizeRepair", "{\"estimateId\": \"" + large + "\"}"));

        answerQuestion.answer(conversation, new Question("Pode autorizar o reparo do orçamento " + large + "?"));

        assertThat(audit(conversation))
                .singleElement()
                .satisfies(call -> assertThat(call)
                        .containsEntry("tool", "authorizeRepair")
                        .containsEntry("outcome", "AWAITING_CONFIRMATION")
                        .containsEntry("result", ""));
    }

    // RN14: the call past the limit did not run either (lesson 08-07).
    @Test
    void theCallPastTheLimitLeavesItsTrail() {
        ConversationId conversation = ConversationId.newOne();
        List<ScriptedChatModel.Reply> replies = new ArrayList<>();
        IntStream.range(0, 45)
                .forEach(i -> replies.add(toolCall(
                        "aurora_policy_checkCoverage",
                        "{\"policyNumber\": \"AUR-2026-000123\", \"coverage\": \"GLASS\"}")));
        model = ScriptedChatModel.of(replies.toArray(ScriptedChatModel.Reply[]::new));

        answerQuestion.answer(conversation, new Question("A minha apólice AUR-2026-000123 cobre vidros?"));

        assertThat(audit(conversation))
                .extracting(call -> call.get("outcome"))
                .containsExactly("ANSWERED", "ANSWERED", "ANSWERED", "ANSWERED", "ANSWERED", "NOT_RUN");
    }

    private List<Map<String, Object>> audit(ConversationId conversation) {
        return sessions
                .getEvents(
                        conversation.value(),
                        EventFilter.builder()
                                .eventTypes(Set.of(EventType.of("TOOL_INVOKED")))
                                .build())
                .stream()
                .map(event -> event.getPayload())
                .toList();
    }
}
