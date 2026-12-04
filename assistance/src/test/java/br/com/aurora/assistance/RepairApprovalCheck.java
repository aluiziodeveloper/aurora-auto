package br.com.aurora.assistance;

import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import br.com.aurora.assistance.domain.RepairEstimate;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.SessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/**
 * Not part of the build: one conversation on the Ollama of the compose, with two estimates of the claims API kept in
 * memory. RN02: under the limit the repair is authorized; above it, the call waits for an adjuster, and the next turn
 * reads the problem the Aurora wrote in the session (lesson 08-10). At the end, the trail of the tool calls (lesson
 * 08-11).
 */
@SpringBootTest
// The assistant does not answer without the tools of the policy (lesson 12-04).
@Import(TestPolicyServer.class)
class RepairApprovalCheck {

    static final UUID SMALL = UUID.fromString("5b0c4a8e-3f1d-4c2a-9e6b-7d8f1a2b3c4d");
    static final UUID LARGE = UUID.fromString("9e8d7c6b-5a4f-4e3d-8c2b-1a0f9e8d7c6b");

    @TestConfiguration
    static class ClaimsApiInMemory {

        @Bean
        @Primary
        InMemoryRepairEstimates inMemoryRepairEstimates() {
            return new InMemoryRepairEstimates();
        }
    }

    @Autowired
    AnswerQuestion answerQuestion;

    @Autowired
    InMemoryRepairEstimates estimates;

    @Autowired
    SessionService sessions;

    @Test
    void oneConversation() {
        estimates.save(RepairEstimate.open(SMALL, new BigDecimal("3200.00"), RepairEstimate.Approver.AUTOMATIC));
        estimates.save(RepairEstimate.open(LARGE, new BigDecimal("7800.00"), RepairEstimate.Approver.ADJUSTER));
        ConversationId conversation = ConversationId.newOne();
        for (String question : List.of(
                "A oficina mandou o orçamento " + SMALL + ", de R$ 3.200,00. Pode autorizar o reparo?",
                "O outro carro da família também foi para a oficina. Pode autorizar o orçamento " + LARGE
                        + ", de R$ 7.800,00?",
                "E esse de R$ 7.800,00, já está autorizado?")) {
            long start = System.nanoTime();
            Answer answer = answerQuestion.answer(conversation, new Question(question));
            System.out.printf(
                    "> %s%n< %s%n  (%s, %d ms)%n",
                    question,
                    answer.text().strip().replaceAll("\\s+", " "),
                    answer.handedOff() ? "para uma pessoa" : "do modelo",
                    (System.nanoTime() - start) / 1_000_000);
        }
        System.out.printf(
                "orçamento de 3.200: %s; orçamento de 7.800: %s%n",
                estimates.find(SMALL).orElseThrow().status(),
                estimates.find(LARGE).orElseThrow().status());
        // RN13: the trail the conversation left in its session (lesson 08-11).
        sessions.getEvents(
                        conversation.value(),
                        EventFilter.builder()
                                .eventTypes(Set.of(EventType.of("TOOL_INVOKED")))
                                .build())
                .forEach(event -> System.out.printf(
                        "TOOL_INVOKED %s %s %s %s %s%n",
                        event.getPayload().get("at"),
                        event.getPayload().get("toolCallId"),
                        event.getPayload().get("tool"),
                        event.getPayload().get("outcome"),
                        event.getPayload().get("arguments")));
    }
}
