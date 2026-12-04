package br.com.aurora.assistance;

import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.text;
import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.toolCall;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.adapters.springai.ScriptedChatModel;
import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.application.ConversationTokens;
import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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

/**
 * RN14: each turn adds what it spent to its conversation, every round of the tool loop counted, and a conversation
 * past the budget goes to a person (lesson 08-07).
 */
@SpringBootTest
@Import(TestPolicyServer.class)
class ConversationTokenBudgetTest {

    static ScriptedChatModel model = script();

    // Two calls to the model in one turn, each reporting 1,000 tokens in and 50 out.
    static ScriptedChatModel script() {
        return ScriptedChatModel.of(
                        toolCall(
                                "aurora_policy_checkCoverage",
                                "{\"policyNumber\": \"AUR-2026-000123\", \"coverage\": \"GLASS\"}"),
                        text("A sua apólice ", "não cobre vidros."))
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
    ConversationTokens tokens;

    @BeforeEach
    void aScriptedModel() {
        model = script();
    }

    @Test
    void aTurnAddsTheTokensOfEveryRoundToItsConversation() {
        ConversationId conversation = ConversationId.newOne();

        answerQuestion.answer(conversation, new Question("A minha apólice AUR-2026-000123 cobre vidros?"));

        assertThat(tokens.spent(conversation)).isEqualTo(2_100);
    }

    @Test
    void aStreamedTurnAddsTheTokensOfEveryRoundToo() {
        ConversationId conversation = ConversationId.newOne();

        answerQuestion.answer(conversation, new Question("A minha apólice AUR-2026-000123 cobre vidros?"), part -> {});

        assertThat(tokens.spent(conversation)).isEqualTo(2_100);
    }

    @Test
    void aConversationPastTheBudgetGoesToAPersonWithoutCallingTheModel() {
        ConversationId conversation = ConversationId.newOne();
        tokens.spend(conversation, 60_000);

        Answer answer =
                answerQuestion.answer(conversation, new Question("A minha apólice AUR-2026-000123 cobre vidros?"));

        assertThat(answer).isEqualTo(Answer.HAND_OFF);
        assertThat(model.prompts()).isEmpty();
    }
}
