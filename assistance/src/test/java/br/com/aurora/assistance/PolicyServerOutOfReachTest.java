package br.com.aurora.assistance;

import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.text;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.adapters.springai.ScriptedChatModel;
import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * The policy server out of reach: the assistant starts, and the client leaves the tools of the policy out while the
 * server cannot be reached, with a WARN in the log (lesson 12-02). The assistant cannot work without them (12-04).
 */
@SpringBootTest(properties = "spring.ai.mcp.client.streamable-http.connections.aurora-policy.url=http://localhost:1")
class PolicyServerOutOfReachTest {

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

    // Without the tools of the policy, the model answered about a coverage with nothing to read (12-01, "cobre
    // guincho").
    // The assistant hands off to a person, and the model is not called (D78; lesson 12-04).
    @Test
    void withoutTheToolsOfThePolicyTheAssistantHandsOffWithoutCallingTheModel() {
        Answer answer = answerQuestion.answer(
                ConversationId.newOne(), new Question("A minha apólice AUR-2026-000123 cobre vidros?"));

        assertThat(answer).isEqualTo(Answer.HAND_OFF);
        assertThat(model.prompts()).isEmpty();
    }

    @Test
    void theSameWhenTheAnswerComesInParts() {
        List<String> parts = new ArrayList<>();

        Answer answer = answerQuestion.answer(
                ConversationId.newOne(), new Question("A minha apólice AUR-2026-000123 cobre vidros?"), parts::add);

        assertThat(answer).isEqualTo(Answer.HAND_OFF);
        assertThat(parts).isEmpty();
        assertThat(model.prompts()).isEmpty();
    }
}
