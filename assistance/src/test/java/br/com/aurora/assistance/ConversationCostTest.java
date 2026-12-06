package br.com.aurora.assistance;

import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.text;
import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.toolCall;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.adapters.springai.ScriptedChatModel;
import br.com.aurora.assistance.adapters.springai.TokenUsageAdvisor;
import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.application.ConversationTokens;
import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.SessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/**
 * RN14 in module 16 (lesson 16-08): what a conversation costs, and who knows when it runs out. Each turn keeps what went
 * into the model and what came out, apart, as a provider prices them apart. Each turn is measured, the rounds of the
 * tool loop added up, with no conversation in the metric. And the turn that spends the budget is counted once, and
 * leaves a line in the log with its conversation: the next one goes to a person (lesson 08-07).
 */
@SpringBootTest
@AutoConfigureMetrics
@Import(TestPolicyServer.class)
class ConversationCostTest {

    static ScriptedChatModel model = script();

    // Two calls to the model in one turn, each reporting 1,000 tokens in and 50 out.
    static ScriptedChatModel script() {
        return ScriptedChatModel.of(
                        toolCall(
                                "aurora_policy_checkCoverage",
                                "{\"policyNumber\": \"AUR-2026-000123\", \"coverage\": \"GLASS\"}"),
                        text("A sua apólice não cobre vidros."))
                .reporting(1_000, 50);
    }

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
                public ChatOptions getOptions() {
                    return model.getOptions();
                }
            };
        }
    }

    static final Question QUESTION = new Question("A minha apólice AUR-2026-000123 cobre vidros?");

    final ListAppender<ILoggingEvent> lines = new ListAppender<>();

    @Autowired
    AnswerQuestion answerQuestion;

    @Autowired
    ConversationTokens tokens;

    @Autowired
    SessionService sessions;

    @Autowired
    MeterRegistry registry;

    @BeforeEach
    void aScriptedModel() {
        model = script();
        registry.clear();
        lines.start();
        logger().addAppender(lines);
    }

    @AfterEach
    void detach() {
        logger().detachAppender(lines);
    }

    @Test
    void aTurnKeepsWhatWentInAndWhatCameOutApart() {
        ConversationId conversation = ConversationId.newOne();

        answerQuestion.answer(conversation, QUESTION);

        assertThat(sessions.getEvents(
                        conversation.value(),
                        EventFilter.builder()
                                .eventTypes(Set.of(EventType.of("TOKENS")))
                                .build()))
                .singleElement()
                .satisfies(turn -> assertThat(turn.getPayload())
                        .containsEntry("tokens", 2_100)
                        .containsEntry("input", 2_000)
                        .containsEntry("output", 100));
    }

    @Test
    void eachTurnIsMeasuredWithTheRoundsAddedUpAndNoConversation() {
        answerQuestion.answer(ConversationId.newOne(), QUESTION);

        DistributionSummary in =
                registry.get("aurora.turn.tokens").tag("type", "input").summary();
        DistributionSummary out =
                registry.get("aurora.turn.tokens").tag("type", "output").summary();
        assertThat(in.count()).isEqualTo(1);
        assertThat(in.totalAmount()).isEqualTo(2_000);
        assertThat(out.totalAmount()).isEqualTo(100);
        assertThat(registry.getMeters())
                .flatExtracting(meter -> meter.getId().getTags())
                .noneMatch(tag -> tag.getKey().contains("conversation"));
    }

    @Test
    void theTurnThatSpendsTheBudgetIsCountedOnceAndLoggedWithItsConversation() {
        ConversationId conversation = ConversationId.newOne();
        tokens.spend(conversation, 59_000);

        answerQuestion.answer(conversation, QUESTION);
        Answer next = answerQuestion.answer(conversation, QUESTION);

        assertThat(next).isEqualTo(Answer.HAND_OFF);
        assertThat(registry.get("aurora.token.budget.spent").counter().count()).isEqualTo(1);
        assertThat(lines.list).singleElement().satisfies(line -> {
            assertThat(line.getLevel()).isEqualTo(Level.WARN);
            assertThat(line.getFormattedMessage()).contains("61100", "60000");
            assertThat(line.getMDCPropertyMap()).containsEntry("conversation", conversation.value());
        });
    }

    @Test
    void aTurnUnderTheBudgetCountsNothing() {
        answerQuestion.answer(ConversationId.newOne(), QUESTION);

        assertThat(registry.find("aurora.token.budget.spent").counter()).isNull();
        assertThat(lines.list).isEmpty();
    }

    private static Logger logger() {
        return (Logger) LoggerFactory.getLogger(TokenUsageAdvisor.class);
    }
}
