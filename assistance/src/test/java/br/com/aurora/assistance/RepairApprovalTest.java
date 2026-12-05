package br.com.aurora.assistance;

import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.text;
import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.toolCall;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.adapters.springai.ScriptedChatModel;
import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import br.com.aurora.assistance.domain.RepairEstimate;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import reactor.core.publisher.Flux;

/** RN02: the model asks for the authorization of a repair, and the approval limit says who answers (lesson 08-10). */
@SpringBootTest
// The assistant does not answer without the tools of the policy (lesson 12-04).
@Import(TestPolicyServer.class)
class RepairApprovalTest {

    static final UUID SMALL = UUID.fromString("00000000-0000-0000-0000-0000000032e0");
    static final UUID LARGE = UUID.fromString("00000000-0000-0000-0000-0000000078e0");

    static ScriptedChatModel model = ScriptedChatModel.of();

    @TestConfiguration
    static class Scripted {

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

        // The claims API of the back office, in memory: the assistant reaches it through this port.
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

    @BeforeEach
    void twoOpenEstimates() {
        estimates.save(RepairEstimate.open(SMALL, new BigDecimal("3200.00"), RepairEstimate.Approver.AUTOMATIC));
        estimates.save(RepairEstimate.open(LARGE, new BigDecimal("7800.00"), RepairEstimate.Approver.ADJUSTER));
    }

    @Test
    void underTheLimitTheRepairIsAuthorizedWithNoPerson() {
        model = ScriptedChatModel.of(
                toolCall("authorizeRepair", "{\"estimateId\": \"" + SMALL + "\"}"),
                text("O reparo de R$ 3.200,00 está autorizado."));

        Answer answer = answerQuestion.answer(
                ConversationId.newOne(), new Question("Pode autorizar o reparo do orçamento " + SMALL + "?"));

        assertThat(answer.text()).isEqualTo("O reparo de R$ 3.200,00 está autorizado.");
        assertThat(estimates.find(SMALL).orElseThrow().status()).isEqualTo(RepairEstimate.Status.AUTHORIZED);
    }

    // The model asks, and the call waits for an adjuster: it does not run, and the insured is told who decides.
    @Test
    void aboveTheLimitTheAssistantNeverApproves() {
        model = ScriptedChatModel.of(
                toolCall("authorizeRepair", "{\"estimateId\": \"" + LARGE + "\"}"),
                text("O reparo de R$ 7.800,00 está autorizado."));

        Answer answer = answerQuestion.answer(
                ConversationId.newOne(), new Question("Pode autorizar o reparo do orçamento " + LARGE + "?"));

        assertThat(answer).isEqualTo(Answer.WITH_ADJUSTER);
        // Not authorized, and parked in the back office for the adjuster: the request outlives this process (15-09).
        assertThat(estimates.find(LARGE).orElseThrow().status()).isEqualTo(RepairEstimate.Status.AWAITING_ADJUSTER);
        assertThat(model.prompts()).hasSize(1);
    }

    // When streaming, the pause is the last part, with the tool call and its key: nothing of it reaches the insured.
    @Test
    void aboveTheLimitTheStreamingAnswerAlsoWaitsForAnAdjuster() {
        model = ScriptedChatModel.of(
                toolCall("authorizeRepair", "{\"estimateId\": \"" + LARGE + "\"}"),
                text("O reparo de R$ 7.800,00 está autorizado."));
        List<String> parts = new ArrayList<>();

        Answer answer = answerQuestion.answer(
                ConversationId.newOne(),
                new Question("Pode autorizar o reparo do orçamento " + LARGE + "?"),
                parts::add);

        assertThat(answer).isEqualTo(Answer.WITH_ADJUSTER);
        assertThat(parts).isEmpty();
        assertThat(estimates.find(LARGE).orElseThrow().status()).isEqualTo(RepairEstimate.Status.AWAITING_ADJUSTER);
    }

    // The session answers a call with no result with a fixed text in English, before the next turn; the Aurora answers
    // it first, with what happened and what to do (lesson 08-10).
    @Test
    void theNextTurnReadsThatAnAdjusterDecides() {
        ConversationId conversation = ConversationId.newOne();
        model = ScriptedChatModel.of(toolCall("authorizeRepair", "{\"estimateId\": \"" + LARGE + "\"}"));
        answerQuestion.answer(conversation, new Question("Pode autorizar o reparo do orçamento " + LARGE + "?"));
        model = ScriptedChatModel.of(text("Um regulador vai analisar o orçamento."));

        answerQuestion.answer(conversation, new Question("E quando sai a resposta?"));

        assertThat(model.prompts().getFirst().getInstructions().stream()
                        .filter(ToolResponseMessage.class::isInstance)
                        .map(ToolResponseMessage.class::cast)
                        .flatMap(message -> message.getResponses().stream())
                        .map(ToolResponseMessage.ToolResponse::responseData))
                .noneMatch(result -> result.contains("No result was recorded"))
                .anyMatch(result -> result.startsWith("{\"problem\":\"O pedido de autorização"));
    }

    // RN02 (lesson 15-09): the adjuster authorized in the back office, and the next turn starts with the decision, as
    // the data of authorizeRepair, before the model reads anything. In the check, the model answered from the history
    // instead of asking again. The decision goes into the conversation once.
    @Test
    void theTurnAfterTheAdjusterDecidesStartsWithTheDecision() {
        ConversationId conversation = ConversationId.newOne();
        model = ScriptedChatModel.of(toolCall("authorizeRepair", "{\"estimateId\": \"" + LARGE + "\"}"));
        answerQuestion.answer(conversation, new Question("Pode autorizar o reparo do orçamento " + LARGE + "?"));
        estimates.save(estimates.find(LARGE).orElseThrow().authorized());
        model = ScriptedChatModel.of(text("Sim, o reparo de R$ 7.800,00 está autorizado."), text("De nada."));

        Answer answer = answerQuestion.answer(conversation, new Question("E agora, já está autorizado?"));
        answerQuestion.answer(conversation, new Question("Obrigado."));

        assertThat(answer.text()).isEqualTo("Sim, o reparo de R$ 7.800,00 está autorizado.");
        assertThat(decisionsIn(model.prompts().getFirst())).isEqualTo(1);
        assertThat(decisionsIn(model.prompts().getLast())).isEqualTo(1);
    }

    private static long decisionsIn(Prompt prompt) {
        return prompt.getInstructions().stream()
                .filter(ToolResponseMessage.class::isInstance)
                .map(ToolResponseMessage.class::cast)
                .flatMap(message -> message.getResponses().stream())
                .filter(result -> result.responseData().contains("AUTHORIZED"))
                .count();
    }
}
