package br.com.aurora.assistance;

import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.text;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.adapters.springai.ScriptedChatModel;
import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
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

/**
 * The authorization server out of reach (lesson 13-10): the policy server is up, but with no token the assistant does
 * not reach it. The same as a server out of reach (12-02): the tools of the policy are left out, and the assistant
 * hands off to a person without calling the model (D78). Not a turn that fails with an error.
 */
@SpringBootTest(properties = "aurora.assistance.auth.issuer=http://localhost:1")
@Import(TestPolicyServer.class)
class AuthorizationServerOutOfReachTest {

    static ScriptedChatModel model = ScriptedChatModel.of(text("Não consigo consultar a sua apólice agora."));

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

    @Autowired
    AnswerQuestion answerQuestion;

    @Autowired
    ReceivedAuthorizations policyServerAuthorizations;

    @Test
    void withNoTokenTheAssistantHandsOffAndTheServerGetsNoRequest() {
        policyServerAuthorizations.clear();

        Answer answer = answerQuestion.answer(
                ConversationId.newOne(), new Question("A minha apólice AUR-2026-000123 cobre vidros?"));

        assertThat(answer).isEqualTo(Answer.HAND_OFF);
        assertThat(model.prompts()).isEmpty();
        assertThat(policyServerAuthorizations.received()).isEmpty();
    }
}
